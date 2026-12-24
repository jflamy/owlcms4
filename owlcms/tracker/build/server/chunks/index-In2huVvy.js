import { EventEmitter } from 'events';
import path from 'path';
import fs from 'fs';
import 'adm-zip';
import { fileURLToPath } from 'url';
import 'ws';

const baseConsole = {
  error: console.error ? console.error.bind(console) : () => {
  },
  warn: console.warn ? console.warn.bind(console) : console.error ? console.error.bind(console) : () => {
  },
  info: console.info ? console.info.bind(console) : console.log ? console.log.bind(console) : () => {
  },
  debug: console.debug ? console.debug.bind(console) : console.log ? console.log.bind(console) : () => {
  },
  trace: console.trace ? console.trace.bind(console) : console.log ? console.log.bind(console) : () => {
  },
  log: console.log ? console.log.bind(console) : () => {
  }
};
const LOG_LEVELS = {
  error: 0,
  warn: 1,
  info: 2,
  debug: 3,
  trace: 4
};
function normalizeLevelName(level) {
  const normalized = (level || "").toString().trim().toLowerCase();
  if (normalized === "warning") return "warn";
  if (normalized === "log") return "info";
  return Object.prototype.hasOwnProperty.call(LOG_LEVELS, normalized) ? normalized : null;
}
function resolveInitialLogLevel() {
  const envLevel = typeof process !== "undefined" ? process.env.LOG_LEVEL : void 0;
  return normalizeLevelName(envLevel) || "info";
}
let currentLogger = normalizeLogger(baseConsole);
let currentLogLevel = resolveInitialLogLevel();
function normalizeLogger(logger2) {
  if (!logger2 || typeof logger2 !== "object") return baseConsole;
  return {
    error: typeof logger2.error === "function" ? logger2.error.bind(logger2) : baseConsole.error,
    warn: typeof logger2.warn === "function" ? logger2.warn.bind(logger2) : baseConsole.warn,
    info: typeof logger2.info === "function" ? logger2.info.bind(logger2) : baseConsole.info,
    debug: typeof logger2.debug === "function" ? logger2.debug.bind(logger2) : baseConsole.debug,
    trace: typeof logger2.trace === "function" ? logger2.trace.bind(logger2) : baseConsole.trace,
    log: typeof logger2.log === "function" ? logger2.log.bind(logger2) : baseConsole.log
  };
}
function shouldLog(level) {
  const normalizedLevel = normalizeLevelName(level) || "info";
  return LOG_LEVELS[normalizedLevel] <= LOG_LEVELS[currentLogLevel];
}
function getTimestamp() {
  const now = /* @__PURE__ */ new Date();
  return now.toTimeString().slice(0, 8) + "." + String(now.getMilliseconds()).padStart(3, "0");
}
const logger = {
  error: (...args) => {
    if (shouldLog("error")) currentLogger.error(`[${getTimestamp()}]`, ...args);
  },
  warn: (...args) => {
    if (shouldLog("warn")) currentLogger.warn(`[${getTimestamp()}]`, ...args);
  },
  info: (...args) => {
    if (shouldLog("info")) currentLogger.info(`[${getTimestamp()}]`, ...args);
  },
  debug: (...args) => {
    if (shouldLog("debug")) currentLogger.debug(`[${getTimestamp()}]`, ...args);
  },
  trace: (...args) => {
    if (shouldLog("trace")) currentLogger.trace(`[${getTimestamp()}]`, ...args);
  },
  log: (levelOrMessage, ...args) => {
    const lvl = normalizeLevelName(levelOrMessage);
    const ts = `[${getTimestamp()}]`;
    if (lvl) {
      if (!shouldLog(lvl)) return;
      switch (lvl) {
        case "error":
          return currentLogger.error(ts, ...args);
        case "warn":
          return currentLogger.warn(ts, ...args);
        case "debug":
          return currentLogger.debug(ts, ...args);
        case "trace":
          return currentLogger.trace(ts, ...args);
        case "info":
          return currentLogger.info(ts, ...args);
      }
    }
    if (!shouldLog("info")) return;
    return currentLogger.log(ts, levelOrMessage, ...args);
  }
};
const LEARNING_MODE = process.env.LEARNING_MODE === "true";
const SAMPLES_DIR = path.resolve(process.env.LEARNING_MODE_DIR || "samples");
if (LEARNING_MODE) {
  try {
    if (!fs.existsSync(SAMPLES_DIR)) {
      fs.mkdirSync(SAMPLES_DIR, { recursive: true });
      logger.info(`[Learning Mode] Created samples directory: ${SAMPLES_DIR}`);
    }
  } catch (err) {
    logger.error(`[Learning Mode] Failed to create samples directory:`, err);
  }
}
function logLearningModeStatus() {
  if (LEARNING_MODE) {
    logger.info("==================================================");
    logger.info("🎓 LEARNING MODE ENABLED");
    logger.info(`   All incoming messages will be saved to:`);
    logger.info(`   ${SAMPLES_DIR}`);
    logger.info("==================================================");
  }
}
const ISO_DATE_TIME = /^(\d{4})(?:-(\d{1,2})-(\d{1,2})(?:[T ](\d{1,2}):(\d{1,2}))?)?(?!\d)/;
function isoParts(value) {
  if (typeof value !== "string") {
    return null;
  }
  const match = value.trim().match(ISO_DATE_TIME);
  if (!match) {
    return null;
  }
  const [year, month, day, hour, minute] = match.slice(1).map((part) => part === void 0 ? void 0 : Number(part));
  return { year, month, day, hour, minute };
}
function pad(value) {
  return String(value).padStart(2, "0");
}
function isoYear(value) {
  const parts = isoParts(value);
  return parts ? String(parts.year) : null;
}
function parseIsoDate(value) {
  const parts = isoParts(value);
  if (!parts) {
    return null;
  }
  return new Date(Date.UTC(parts.year, (parts.month ?? 1) - 1, parts.day ?? 1));
}
function formatIsoDate(value) {
  const parts = isoParts(value);
  if (!parts || parts.month === void 0) {
    return "";
  }
  return `${parts.year}-${pad(parts.month)}-${pad(parts.day)}`;
}
function formatIsoTime(value) {
  const parts = isoParts(value);
  if (!parts || parts.hour === void 0) {
    return "";
  }
  return `${pad(parts.hour)}:${pad(parts.minute)}`;
}
function compareIsoDateTimes(left, right) {
  const leftParts = isoParts(left);
  const rightParts = isoParts(right);
  if (!leftParts) return rightParts ? 1 : 0;
  if (!rightParts) return -1;
  for (const key of ["year", "month", "day", "hour", "minute"]) {
    const difference = (leftParts[key] ?? 0) - (rightParts[key] ?? 0);
    if (difference !== 0) return difference;
  }
  return 0;
}
function legacyDateToIso(value) {
  if (!Array.isArray(value) || value.length < 3) {
    return value;
  }
  const [year, month, day, hour, minute] = value.map(Number);
  if (![year, month, day].every(Number.isFinite)) {
    return value;
  }
  const date = `${year}-${pad(month)}-${pad(day)}`;
  return Number.isFinite(hour) ? `${date}T${pad(hour)}:${pad(minute || 0)}:00` : date;
}
function parseV2Database(params) {
  if (process.env.V2_PARSER_DEBUG === "true") {
    logger.debug("[V2 Parser] Parsing V2 format database");
  }
  const db = params.database || params;
  const providedChecksum = params?.databaseChecksum || params?.checksum || db?.databaseChecksum || null;
  if (!db.athletes || !Array.isArray(db.athletes)) {
    logger.error("[V2 Parser] No athletes array found in V2 format");
    return null;
  }
  if (process.env.V2_PARSER_DEBUG === "true") {
    logger.debug(`[V2 Parser] Processing ${db.athletes.length} athletes`);
    logger.debug(`[V2 Parser] Has ageGroups: ${!!db.ageGroups} count: ${db.ageGroups?.length || 0}`);
    logger.debug(`[V2 Parser] Has competition: ${!!db.competition}`);
    logger.debug(`[V2 Parser] Has platforms: ${!!db.platforms} count: ${db.platforms?.length || 0}`);
    logger.debug(`[V2 Parser] Has teams: ${!!db.teams} count: ${db.teams?.length || 0}`);
  }
  const teamMap = buildTeamMap(db.teams || []);
  const categoryMap = buildCategoryMap(db.ageGroups || []);
  if (process.env.V2_PARSER_DEBUG === "true") {
    logger.debug(`[V2 Parser] Built category map with ${categoryMap.size} entries`);
  }
  const athletes = db.athletes.map((athlete) => normalizeV2Athlete(athlete, teamMap, categoryMap));
  const categories = extractV2Categories(db.ageGroups || []);
  const championships = normalizeV2Championships(db.championships || []);
  const championshipMap = buildChampionshipMap(championships);
  const fops = extractV2FOPs(db.platforms || []);
  const sessions = (db.sessions || []).map((session) => ({
    ...session,
    weighInTime: legacyDateToIso(session.weighInTime),
    competitionTime: legacyDateToIso(session.competitionTime)
  }));
  const records = (db.records || []).map((record) => Array.isArray(record.recordDate) ? { ...record, recordDate: legacyDateToIso(record.recordDate) } : record);
  const competitionDate = legacyDateToIso(db.competition?.competitionDate);
  const competitionEndDate = legacyDateToIso(db.competition?.competitionEndDate);
  const technicalOfficials = db.technicalOfficials || [];
  const technicalOfficialsTimetable = db.technicalOfficialsTimetable || [];
  const result = {
    formatVersion: "2.0",
    exportDate: db.exportDate || null,
    athletes,
    championships,
    championshipMap,
    ageGroups: db.ageGroups || [],
    categories,
    fops,
    sessions,
    records,
    technicalOfficials,
    technicalOfficialsTimetable,
    platforms: db.platforms || [],
    teams: db.teams || [],
    competition: {
      name: db.competition?.competitionName || "Competition",
      city: db.competition?.competitionCity || "",
      competitionCity: db.competition?.competitionCity || "",
      competitionSite: db.competition?.competitionSite || "",
      date: formatIsoDate(competitionDate) || (/* @__PURE__ */ new Date()).toISOString().split("T")[0],
      localizedCompetitionDate: db.competition?.localizedCompetitionDate || "",
      organizer: db.competition?.competitionOrganizer || "",
      competitionOrganizer: db.competition?.competitionOrganizer || "",
      federation: db.competition?.federation || "",
      scoringSystem: db.competition?.scoringSystem || "",
      ...db.competition,
      competitionDate,
      competitionEndDate
    },
    config: db.config || {},
    initialized: true,
    lastUpdate: Date.now(),
    databaseChecksum: providedChecksum || db.databaseChecksum || null
  };
  logger.info(`[V2 Parser] ✅ Parsed ${athletes.length} athletes, ${categories.length} categories, ${championships.length} championships, ${fops.length} FOPs, ${records.length} records, ${technicalOfficials.length} officials, ${technicalOfficialsTimetable.length} timetable entries`);
  return result;
}
function buildTeamMap(teams) {
  const map = /* @__PURE__ */ new Map();
  for (const team of teams) {
    if (team.id && team.name) {
      map.set(team.id, team.name);
    }
  }
  return map;
}
function buildChampionshipMap(championships) {
  const map = {};
  for (const championship of championships) {
    if (championship?.name) {
      map[championship.name] = championship;
    }
  }
  return map;
}
function normalizeV2Championships(championships) {
  if (!Array.isArray(championships)) {
    return [];
  }
  return championships.map(normalizeV2Championship).filter(Boolean);
}
function normalizeV2Championship(championship) {
  if (!championship || typeof championship !== "object") {
    return null;
  }
  return {
    ...championship,
    name: championship.name ?? null,
    type: championship.type ?? null,
    scoringSystem: championship.scoringSystem ?? null,
    bestAthleteScoringSystem: championship.bestAthleteScoringSystem ?? null,
    bestSnatchScoringSystem: championship.bestSnatchScoringSystem ?? null,
    bestCJScoringSystem: championship.bestCJScoringSystem ?? null,
    snatchCJTotalMedals: championship.snatchCJTotalMedals ?? null,
    teamPoints1st: championship.teamPoints1st ?? null,
    teamPoints2nd: championship.teamPoints2nd ?? null,
    teamPoints3rd: championship.teamPoints3rd ?? null,
    mensBestN: championship.mensBestN ?? null,
    womensBestN: championship.womensBestN ?? null,
    mixedMensBestN: championship.mixedMensBestN ?? null,
    mixedWomensBestN: championship.mixedWomensBestN ?? null,
    mixedBestN: championship.mixedBestN ?? null,
    explicitTeamSize: championship.explicitTeamSize ?? null,
    maxTeamSize: championship.maxTeamSize ?? null,
    maxPerCategory: championship.maxPerCategory ?? null,
    explicitMixedTeamMembers: championship.explicitMixedTeamMembers ?? null,
    genderedTeamsEnabled: championship.genderedTeamsEnabled ?? true,
    mixedTeamEnabled: championship.mixedTeamEnabled ?? false,
    teamScoringSystem: championship.teamScoringSystem ?? null,
    mixedTeamScoringSystem: championship.mixedTeamScoringSystem ?? null
  };
}
function buildCategoryMap(ageGroups) {
  const map = /* @__PURE__ */ new Map();
  for (const ageGroup of ageGroups) {
    const ageGroupCode = ageGroup.code || "";
    if (ageGroup.categories && Array.isArray(ageGroup.categories)) {
      for (const category of ageGroup.categories) {
        const gender = category.gender || "";
        const maxWeight = category.maximumWeight;
        const weightStr = maxWeight > 130 ? "999" : String(Math.round(maxWeight));
        const computedCode = ageGroupCode ? `${ageGroupCode}_${gender}${weightStr}` : `${gender}${weightStr}`;
        if (category.categoryName) {
          map.set(computedCode, category.categoryName);
        }
      }
    }
  }
  return map;
}
function normalizeV2Athlete(athlete, teamMap, categoryMap) {
  const teamName = athlete.team ? teamMap.get(athlete.team) : null;
  const categoryName = athlete.categoryCode ? categoryMap.get(athlete.categoryCode) || athlete.categoryCode : null;
  const athleteKey = athlete.key;
  const fullBirthDate = legacyDateToIso(athlete.fullBirthDate);
  return {
    // ===== RAW V2 DATA (from OWLCMS export) =====
    // Identity - raw V2 fields (numeric types)
    startNumber: athlete.startNumber,
    lotNumber: athlete.lotNumber,
    firstName: athlete.firstName,
    lastName: athlete.lastName,
    // Category - raw V2 field (string code)
    categoryCode: athlete.categoryCode,
    // Physical - raw V2 fields (numeric types)
    gender: athlete.gender,
    bodyWeight: athlete.bodyWeight,
    presumedBodyWeight: athlete.presumedBodyWeight,
    yearOfBirth: isoYear(fullBirthDate),
    fullBirthDate,
    // Team - raw V2 field (numeric ID)
    team: athlete.team,
    // Keep original numeric ID
    // Session - raw V2 field
    sessionName: athlete.sessionName,
    // Administrative - raw V2 fields
    membership: athlete.membership,
    federationCodes: athlete.federationCodes,
    entryTotal: athlete.entryTotal,
    qualifyingTotal: athlete.qualifyingTotal,
    eligibleForIndividualRanking: athlete.eligibleForIndividualRanking,
    individualEligibilityStatus: athlete.individualEligibilityStatus ?? null,
    // Snatch attempts - raw V2 fields (numeric values, null for empty)
    snatch1Declaration: athlete.snatch1Declaration,
    snatch1Change1: athlete.snatch1Change1,
    snatch1Change2: athlete.snatch1Change2,
    snatch1ActualLift: athlete.snatch1ActualLift,
    snatch1AutomaticProgression: athlete.snatch1AutomaticProgression,
    snatch1LiftTime: athlete.snatch1LiftTime,
    snatch1Decisions: athlete.snatch1Decisions ?? null,
    snatch2Declaration: athlete.snatch2Declaration,
    snatch2Change1: athlete.snatch2Change1,
    snatch2Change2: athlete.snatch2Change2,
    snatch2ActualLift: athlete.snatch2ActualLift,
    snatch2AutomaticProgression: athlete.snatch2AutomaticProgression,
    snatch2LiftTime: athlete.snatch2LiftTime,
    snatch2Decisions: athlete.snatch2Decisions ?? null,
    snatch3Declaration: athlete.snatch3Declaration,
    snatch3Change1: athlete.snatch3Change1,
    snatch3Change2: athlete.snatch3Change2,
    snatch3ActualLift: athlete.snatch3ActualLift,
    snatch3AutomaticProgression: athlete.snatch3AutomaticProgression,
    snatch3LiftTime: athlete.snatch3LiftTime,
    snatch3Decisions: athlete.snatch3Decisions ?? null,
    // Clean & Jerk attempts - raw V2 fields (numeric values, null for empty)
    cleanJerk1Declaration: athlete.cleanJerk1Declaration,
    cleanJerk1Change1: athlete.cleanJerk1Change1,
    cleanJerk1Change2: athlete.cleanJerk1Change2,
    cleanJerk1ActualLift: athlete.cleanJerk1ActualLift,
    cleanJerk1AutomaticProgression: athlete.cleanJerk1AutomaticProgression,
    cleanJerk1LiftTime: athlete.cleanJerk1LiftTime,
    cleanJerk1Decisions: athlete.cleanJerk1Decisions ?? null,
    cleanJerk2Declaration: athlete.cleanJerk2Declaration,
    cleanJerk2Change1: athlete.cleanJerk2Change1,
    cleanJerk2Change2: athlete.cleanJerk2Change2,
    cleanJerk2ActualLift: athlete.cleanJerk2ActualLift,
    cleanJerk2AutomaticProgression: athlete.cleanJerk2AutomaticProgression,
    cleanJerk2LiftTime: athlete.cleanJerk2LiftTime,
    cleanJerk2Decisions: athlete.cleanJerk2Decisions ?? null,
    cleanJerk3Declaration: athlete.cleanJerk3Declaration,
    cleanJerk3Change1: athlete.cleanJerk3Change1,
    cleanJerk3Change2: athlete.cleanJerk3Change2,
    cleanJerk3ActualLift: athlete.cleanJerk3ActualLift,
    cleanJerk3AutomaticProgression: athlete.cleanJerk3AutomaticProgression,
    cleanJerk3LiftTime: athlete.cleanJerk3LiftTime,
    cleanJerk3Decisions: athlete.cleanJerk3Decisions ?? null,
    // Votes and jury decision per lift (OWLCMS 69.1 and later), keyed "1" to "6"
    liftVotes: athlete.liftVotes ?? null,
    // Results - raw V2 fields (numeric values computed by OWLCMS)
    bestSnatch: athlete.bestSnatch,
    bestCleanJerk: athlete.bestCleanJerk,
    total: athlete.total,
    // Scoring - raw V2 fields (numeric values computed by OWLCMS)
    sinclair: athlete.sinclair,
    sinclairFactor: athlete.sinclairFactor,
    smm: athlete.smm,
    smmFactor: athlete.smmFactor,
    robi: athlete.robi,
    robiPoints: athlete.robiPoints,
    ageAdjustedTotal: athlete.ageAdjustedTotal,
    customScore: athlete.customScore,
    // Rankings - raw V2 fields (numeric values computed by OWLCMS)
    snatchRank: athlete.snatchRank,
    cleanJerkRank: athlete.cleanJerkRank,
    totalRank: athlete.totalRank,
    sinclairRank: athlete.sinclairRank,
    customRank: athlete.customRank,
    combinedRank: athlete.combinedRank,
    // Participations, with the registration category first
    participations: orderParticipationsByRegistrationCategory(
      athlete.participations,
      athlete.categoryCode
    ),
    // ===== DERIVED DATA (computed by tracker for convenience) =====
    // Derived: Athlete key (from OWLCMS key field)
    id: athleteKey,
    key: athleteKey,
    // Alias for consistency - both 'id' and 'key' contain the same value
    // Derived: Full name from firstName + lastName
    fullName: `${athlete.firstName || ""} ${athlete.lastName || ""}`.trim(),
    // Derived: Team name resolved from numeric ID
    teamName,
    // Derived: Category name resolved from categoryCode via ageGroups lookup
    categoryName,
    // Translated display name (e.g., "M89 Senior")
    category: categoryName,
    // Alias for categoryName (display purposes)
    // Derived: Aliases
    group: athlete.sessionName,
    // Alias for sessionName
    name: `${athlete.firstName || ""} ${athlete.lastName || ""}`.trim()
    // Alias for fullName
  };
}
function orderParticipationsByRegistrationCategory(participations, registrationCategoryCode) {
  if (!Array.isArray(participations)) {
    return [];
  }
  if (participations.length < 2 || !registrationCategoryCode) {
    return participations;
  }
  const registrationIndex = participations.findIndex(
    (participation) => participation.categoryCode === registrationCategoryCode
  );
  if (registrationIndex <= 0) {
    return participations;
  }
  return [
    participations[registrationIndex],
    ...participations.slice(0, registrationIndex),
    ...participations.slice(registrationIndex + 1)
  ];
}
function extractV2Categories(ageGroups) {
  const categories = [];
  for (const ageGroup of ageGroups) {
    if (ageGroup.categories && Array.isArray(ageGroup.categories)) {
      for (const category of ageGroup.categories) {
        categories.push({
          id: category.id,
          code: category.code,
          name: category.name,
          gender: category.gender,
          minimumWeight: category.minimumWeight,
          maximumWeight: category.maximumWeight,
          qualifyingTotal: category.qualifyingTotal ?? 0,
          ageGroupCode: ageGroup.code,
          ageGroupName: ageGroup.championshipName || ageGroup.code
        });
      }
    }
  }
  return categories;
}
function extractV2FOPs(platforms) {
  if (!platforms || platforms.length === 0) {
    return ["A"];
  }
  return platforms.map((platform) => platform.name || platform);
}
function parseOptionalMillis$1(value) {
  if (value === void 0 || value === null || value === "") {
    return null;
  }
  const parsed = parseInt(value, 10);
  return Number.isNaN(parsed) ? null : parsed;
}
function deriveLegacyAthleteWarningThresholds$1(duration) {
  if (duration === 12e4) {
    return { initialWarningMillis: 9e4, finalWarningMillis: 3e4 };
  }
  if (duration === 6e4) {
    return { initialWarningMillis: -1, finalWarningMillis: 3e4 };
  }
  return { initialWarningMillis: null, finalWarningMillis: null };
}
function resolveAthleteDuration(fopUpdate, athleteTimeRemaining, athleteEvent) {
  const explicitDuration = parseOptionalMillis$1(fopUpdate?.timeAllowed);
  if (explicitDuration !== null) {
    return explicitDuration;
  }
  if ((athleteEvent === "SetTime" || athleteEvent === "StartTime") && (athleteTimeRemaining === 12e4 || athleteTimeRemaining === 6e4)) {
    return athleteTimeRemaining;
  }
  return 6e4;
}
function resolveAthleteWarningThresholds(fopUpdate, athleteDuration) {
  let initialWarningMillis = parseOptionalMillis$1(fopUpdate?.athleteInitialWarningMillis);
  let finalWarningMillis = parseOptionalMillis$1(fopUpdate?.athleteFinalWarningMillis);
  const legacy = deriveLegacyAthleteWarningThresholds$1(athleteDuration);
  if (initialWarningMillis === null) {
    initialWarningMillis = legacy.initialWarningMillis;
  }
  if (finalWarningMillis === null) {
    finalWarningMillis = legacy.finalWarningMillis;
  }
  return { initialWarningMillis, finalWarningMillis };
}
function extractTimers(fopUpdate, language = "en") {
  const athleteEvent = fopUpdate?.athleteTimerEventType;
  const athleteTimeRemaining = parseInt(fopUpdate?.athleteMillisRemaining || 0);
  const athleteDuration = resolveAthleteDuration(fopUpdate, athleteTimeRemaining, athleteEvent);
  const { initialWarningMillis, finalWarningMillis } = resolveAthleteWarningThresholds(fopUpdate, athleteDuration);
  const fopState = String(fopUpdate?.fopState || "").toUpperCase();
  const hasTimerSignal = Boolean(athleteEvent || fopUpdate?.breakTimerEventType);
  const isInactive = fopState === "INACTIVE" && !hasTimerSignal;
  const athleteState = athleteEvent === "StartTime" ? "running" : athleteEvent === "StopTime" ? "stopped" : athleteEvent === "SetTime" ? "set" : athleteEvent ? String(athleteEvent).toLowerCase() : "stopped";
  const athleteStartMillis = parseInt(fopUpdate?.athleteStartTimeMillis || 0);
  let athleteLiveRemaining = athleteTimeRemaining;
  let athleteEndMillis = null;
  if (athleteState === "running" && athleteStartMillis > 0 && athleteTimeRemaining > 0) {
    athleteEndMillis = athleteStartMillis + athleteTimeRemaining;
    athleteLiveRemaining = Math.max(0, athleteEndMillis - Date.now());
  }
  const athleteTimer = {
    type: "athlete",
    state: athleteState,
    isActive: !isInactive && Boolean(athleteEvent || athleteTimeRemaining > 0),
    visible: !isInactive && Boolean(athleteEvent || athleteTimeRemaining > 0),
    timeRemaining: athleteLiveRemaining,
    duration: athleteDuration,
    initialWarningMillis,
    finalWarningMillis,
    startTime: athleteStartMillis || null,
    endTimeMillis: athleteEndMillis
  };
  const breakEvent = fopUpdate?.breakTimerEventType;
  const breakRemainingReported = parseInt(fopUpdate?.breakMillisRemaining || 0);
  const breakStartMillisReported = parseInt(fopUpdate?.breakStartTimeMillis || fopUpdate?.breakStartTime || 0);
  const breakEndMillisReported = parseOptionalMillis$1(fopUpdate?.breakEndTimeMillis);
  const indefiniteBreak = fopUpdate?.indefiniteBreak === true || fopUpdate?.indefiniteBreak === "true";
  const breakTimerStarted = breakStartMillisReported > 0;
  const mode = String(fopUpdate?.mode || "").toUpperCase();
  const breakFlag = fopUpdate?.break === true || fopUpdate?.break === "true";
  const normBreakEvent = (breakEvent || "").toString().toLowerCase();
  const breakPaused = normBreakEvent.includes("pause") || normBreakEvent === "breakpaused";
  const athleteTimerStarting = athleteEvent === "StartTime" && fopState !== "BREAK" && !breakFlag;
  const isSessionDone = mode === "SESSION_DONE";
  const isCeremony = mode === "CEREMONY";
  const inBreakState = !breakPaused && !athleteTimerStarting && !isCeremony && (fopState === "BREAK" || normBreakEvent.includes("start") || normBreakEvent === "breakstarted" || isSessionDone);
  let computedBreakRemaining = 0;
  let breakDisplayText = null;
  let breakEndMillis = null;
  if (mode === "INTERRUPTION" && inBreakState) {
    breakDisplayText = language === "no" ? "STOPP" : "STOP";
  } else if (inBreakState) {
    if (breakEndMillisReported !== null) {
      breakEndMillis = breakEndMillisReported;
      computedBreakRemaining = Math.max(0, breakEndMillis - Date.now());
    } else if (breakRemainingReported > 0 && breakStartMillisReported > 0) {
      breakEndMillis = breakStartMillisReported + breakRemainingReported;
      const now = Date.now();
      computedBreakRemaining = Math.max(0, breakEndMillis - now);
    } else if (!breakRemainingReported && breakStartMillisReported > 0) {
      const assumedDuration = 6e5;
      breakEndMillis = breakStartMillisReported + assumedDuration;
      const now = Date.now();
      computedBreakRemaining = Math.max(0, breakEndMillis - now);
    }
  }
  const breakTimer = {
    type: "break",
    state: inBreakState ? "running" : "stopped",
    isActive: !isInactive && inBreakState,
    visible: !isInactive && !isSessionDone && inBreakState && (!indefiniteBreak && breakTimerStarted || Boolean(breakDisplayText)),
    timeRemaining: computedBreakRemaining,
    // 0 if no timing data
    duration: breakRemainingReported || parseInt(fopUpdate?.breakTimeAllowed || fopUpdate?.timeAllowed || 6e5),
    startTime: breakStartMillisReported || null,
    endTimeMillis: breakEndMillis,
    displayText: breakDisplayText
    // "STOP"/"STOPP" for INTERRUPTION mode, null otherwise
  };
  const athleteTimerDisplayReady = fopUpdate?.athleteTimerDisplayReady !== false;
  athleteTimer.visible = !isInactive && !isSessionDone && !isCeremony && !inBreakState && athleteTimerDisplayReady && athleteTimer.isActive;
  return { timer: athleteTimer, breakTimer };
}
function computeDisplayMode(timer, breakTimer, decision) {
  const decisionPresent = Boolean(decision?.visible);
  const decisionSignalPresent = decisionPresent || Boolean(decision?.type) || Boolean(decision?.down);
  let displayMode = decisionPresent ? "decision" : breakTimer?.visible ? "break" : timer?.visible && !decisionSignalPresent ? "athlete" : "none";
  if (!decisionPresent && breakTimer && breakTimer.state === "running" && breakTimer.visible) {
    displayMode = "break";
    try {
      if (timer) timer.visible = false;
    } catch (e) {
    }
  }
  const displayClass = `show-${displayMode}`;
  const activeTimer = displayMode === "break" ? breakTimer : timer;
  return { displayMode, displayClass, activeTimer };
}
function extractDecisionState(fopUpdate) {
  const eventType = fopUpdate?.athleteTimerEventType;
  const mode = String(fopUpdate?.mode || "").toUpperCase();
  const fopState = String(fopUpdate?.fopState || "").toUpperCase();
  const isSessionDone = mode === "SESSION_DONE";
  const isBreakState = fopState === "BREAK" || mode.startsWith("LIFT_COUNTDOWN") || fopUpdate?.break === true || fopUpdate?.break === "true";
  const juryInfo = {
    decisionState: fopUpdate?.decisionState || null,
    adjudicationDecision: fopUpdate?.adjudicationDecision || null,
    adjudicationDecisionReceivedAt: fopUpdate?.adjudicationDecisionReceivedAt || null,
    juryEventType: fopUpdate?.juryEventType || null
  };
  if (eventType === "StartTime" || isSessionDone || isBreakState) {
    return {
      visible: false,
      type: null,
      isSingleReferee: false,
      ref1: null,
      ref2: null,
      ref3: null,
      down: false,
      ...juryInfo
    };
  }
  const isInitialDecision = fopUpdate?.decisionEventType === "INITIAL_DECISION";
  const isVisible = fopUpdate?.decisionsVisible === "true" || fopUpdate?.decisionEventType === "FULL_DECISION" || fopUpdate?.down === "true" || isInitialDecision;
  const isSingleReferee = fopUpdate?.singleReferee === "true" || fopUpdate?.singleReferee === true;
  const mapDecision = (value) => {
    if (value === "true") return "good";
    if (value === "false") return "bad";
    return null;
  };
  const isDownOnly = (fopUpdate?.down === "true" || isInitialDecision) && fopUpdate?.decisionEventType !== "FULL_DECISION";
  return {
    visible: Boolean(isVisible),
    type: fopUpdate?.decisionEventType || null,
    isSingleReferee,
    ref1: isDownOnly ? null : mapDecision(fopUpdate?.d1),
    ref2: isDownOnly ? null : mapDecision(fopUpdate?.d2),
    ref3: isDownOnly ? null : mapDecision(fopUpdate?.d3),
    down: fopUpdate?.down === "true" || isInitialDecision,
    ...juryInfo
  };
}
function extractDecisionDisplayDefaults(fopUpdate) {
  const flag = (value) => value === void 0 || value === null ? void 0 : value === true || value === "true";
  return {
    juryDecisionsOnAttemptBoard: flag(fopUpdate?.juryDecisionsOnAttemptBoard),
    juryDecisionsOnScoreboard: flag(fopUpdate?.juryDecisionsOnScoreboard),
    decisionSectionOnWarmupScoreboard: flag(fopUpdate?.decisionSectionOnWarmupScoreboard),
    decisionSectionStopwatch: flag(fopUpdate?.decisionSectionStopwatch),
    decisionSectionShowAgeGroups: flag(fopUpdate?.decisionSectionShowAgeGroups)
  };
}
function extractTimerAndDecisionState(fopUpdate, language = "en") {
  const { timer, breakTimer } = extractTimers(fopUpdate, language);
  const decision = extractDecisionState(fopUpdate);
  const { displayMode, displayClass, activeTimer } = computeDisplayMode(timer, breakTimer, decision);
  return {
    timer,
    breakTimer,
    decision,
    displayMode,
    displayClass,
    activeTimer
  };
}
const DEFAULT_DECISION_BLOCK_HOLD_MS = 2e4;
const DECISION_BLOCK_LABEL_KEYS = [
  "PublicMsg.JuryDeliberation",
  "PublicMsg.AdjudicationPanelReview",
  "PublicMsg.JuryReview",
  "PublicMsg.JuryRefereeDiscussion",
  "PublicMsg.CHALLENGE",
  "PublicMsg.AdjudicationPanelVote",
  "PublicMsg.JuryVote",
  "JuryDialog.GoodLiftLabel",
  "JuryDialog.BadLiftLabel",
  "Jury.StandsAsCalled",
  ...Array.from({ length: 17 }, (_, i) => `Jury.incorrect.${i + 1}`)
];
const JURY_BREAK_TYPES = /* @__PURE__ */ new Set(["JURY", "CHALLENGE"]);
const LIFTS_DONE_BREAK_TYPES = /* @__PURE__ */ new Set(["FIRST_CJ", "GROUP_DONE"]);
function cleanText(value) {
  if (value === null || value === void 0) return "";
  return String(value).replace(/&ndash;/g, "–").replace(/&mdash;/g, "—").trim();
}
function parseOptionalBool(value) {
  if (value === true || value === "true") return true;
  if (value === false || value === "false") return false;
  return null;
}
function parseOptionalInt(value) {
  if (value === null || value === void 0 || value === "") return null;
  const parsed = Number.parseInt(String(value), 10);
  return Number.isNaN(parsed) ? null : parsed;
}
function boolToCell(value) {
  if (value === true || value === "true") return "white";
  if (value === false || value === "false") return "red";
  return "empty";
}
function hasAnyDecisionLight(refs) {
  return Array.isArray(refs) && refs.some((c) => c === "white" || c === "red");
}
function normalizeRefCells(rawRefs) {
  if (!Array.isArray(rawRefs)) return ["empty", "empty", "empty"];
  return [0, 1, 2].map((index2) => {
    const cell = rawRefs[index2];
    return cell === "white" || cell === "red" ? cell : "empty";
  });
}
function refLightsFromBooleans(decisions) {
  if (!Array.isArray(decisions) || decisions.length === 0) return null;
  const c0 = boolToCell(decisions[0]);
  const c1 = boolToCell(decisions[1]);
  const c2 = boolToCell(decisions[2]);
  const refs = [c0, c1, c2];
  if (!hasAnyDecisionLight(refs)) return null;
  const singleRef = c0 === "empty" && c2 === "empty" && c1 !== "empty";
  return { singleRef, refs };
}
function refLightsFromDecisionPayload(decisionState, params) {
  if (decisionState && Array.isArray(decisionState.refs)) {
    const singleRef2 = decisionState.singleRef === true;
    const refs2 = normalizeRefCells(decisionState.refs);
    if (hasAnyDecisionLight(refs2)) {
      return { singleRef: singleRef2, refs: refs2 };
    }
  }
  const singleRef = params?.singleLight === true || params?.singleLight === "true" || params?.singleReferee === true || params?.singleReferee === "true";
  const d1 = boolToCell(params?.d1);
  const d2 = boolToCell(params?.d2 ?? (singleRef ? params?.decision : null));
  const d3 = boolToCell(params?.d3);
  const refs = singleRef ? ["empty", d2, "empty"] : [d1, d2, d3];
  return hasAnyDecisionLight(refs) ? { singleRef, refs } : null;
}
function resolveReviewLabelKey(decisionState, deliberationType) {
  const review = decisionState?.review;
  const isChallenge = deliberationType === "CHALLENGE" || review === "challenge";
  const isReview = isChallenge || deliberationType === "START_DELIBERATION" || review && review !== "none";
  if (!isReview) return null;
  if (decisionState?.reviewVoteCalled === true) {
    return decisionState?.panelProcedure === true ? "PublicMsg.AdjudicationPanelVote" : "PublicMsg.JuryVote";
  }
  if (isChallenge) return "PublicMsg.CHALLENGE";
  if (decisionState?.summonBreak === true) return "PublicMsg.JuryRefereeDiscussion";
  if (decisionState?.panelReview === true || decisionState?.panelProcedure === true) {
    return "PublicMsg.AdjudicationPanelReview";
  }
  if (decisionState?.juryReview === true) return "PublicMsg.JuryReview";
  return "PublicMsg.JuryDeliberation";
}
function buildDecisionBlockLabels(translations) {
  const labels = {};
  for (const key of DECISION_BLOCK_LABEL_KEYS) {
    if (translations?.[key]) {
      labels[key] = translations[key];
    }
  }
  return labels;
}
function allJurorsVoted(juryCells) {
  if (!Array.isArray(juryCells) || juryCells.length === 0) return false;
  return juryCells.every((cell) => cell === "white" || cell === "red");
}
function cloneAthlete(athlete) {
  if (!athlete) return null;
  return {
    key: athlete.key ?? null,
    startNumber: athlete.startNumber !== void 0 && athlete.startNumber !== null ? String(athlete.startNumber) : "",
    fullName: cleanText(athlete.fullName),
    ageGroups: cleanText(athlete.ageGroups)
  };
}
function cloneRefLights(lights) {
  if (!lights) return null;
  return {
    singleRef: lights.singleRef === true,
    refs: [...lights.refs]
  };
}
function cloneVerdict(verdict) {
  if (!verdict) return null;
  return { ...verdict };
}
function createDecisionBlockState(holdMs = DEFAULT_DECISION_BLOCK_HOLD_MS) {
  return {
    state: "ready",
    sequence: 0,
    reviewedAthlete: null,
    refLights: null,
    reviewedRefLights: null,
    jurySize: 0,
    juryVoteComplete: false,
    deliberationType: null,
    reviewLabelKey: null,
    reviewStartMillis: null,
    verdict: null,
    startedAt: null,
    holdMs,
    expiresAt: null
  };
}
function toReady(block) {
  const changed = block.state !== "ready" || block.reviewedAthlete !== null || block.refLights !== null || block.verdict !== null || block.reviewLabelKey !== null || block.expiresAt !== null;
  block.state = "ready";
  block.reviewedAthlete = null;
  block.refLights = null;
  block.reviewedRefLights = null;
  block.juryVoteComplete = false;
  block.deliberationType = null;
  block.reviewLabelKey = null;
  block.reviewStartMillis = null;
  block.verdict = null;
  block.startedAt = null;
  block.expiresAt = null;
  if (changed) {
    block.sequence += 1;
  }
}
function startHold(block, now) {
  block.startedAt = now;
  block.expiresAt = now + block.holdMs;
}
function clearHold(block) {
  block.startedAt = null;
  block.expiresAt = null;
}
function expireDecisionBlockIfNeeded(block, now = Date.now()) {
  if (!block) return false;
  const verdictShown2 = block.state === "deliberation" && block.verdict !== null;
  if ((block.state === "decision" || verdictShown2) && block.expiresAt !== null && now >= block.expiresAt) {
    toReady(block);
    return true;
  }
  return false;
}
function snapshotDecisionBlock(block, now = Date.now()) {
  if (!block) {
    return {
      state: "ready",
      sequence: 0,
      athlete: null,
      refLights: null,
      deliberationType: null,
      reviewLabelKey: null,
      reviewStartMillis: null,
      verdict: null,
      startedAt: null,
      holdMs: DEFAULT_DECISION_BLOCK_HOLD_MS,
      expiresAt: null,
      waitingForJury: false
    };
  }
  expireDecisionBlockIfNeeded(block, now);
  return {
    state: block.state,
    sequence: block.sequence,
    athlete: cloneAthlete(block.reviewedAthlete),
    refLights: cloneRefLights(block.refLights),
    deliberationType: block.deliberationType,
    reviewLabelKey: block.reviewLabelKey,
    reviewStartMillis: block.reviewStartMillis,
    verdict: cloneVerdict(block.verdict),
    startedAt: block.startedAt,
    holdMs: block.holdMs,
    expiresAt: block.expiresAt,
    waitingForJury: block.state === "decision" && block.jurySize > 0 && !block.juryVoteComplete
  };
}
function enterDeliberation(block, { deliberationType, decisionState, athlete, reviewedLights, now }) {
  block.state = "deliberation";
  block.deliberationType = deliberationType;
  block.reviewedAthlete = athlete ? cloneAthlete(athlete) : block.reviewedAthlete;
  block.refLights = reviewedLights ? cloneRefLights(reviewedLights) : block.refLights;
  block.reviewedRefLights = cloneRefLights(block.refLights);
  block.verdict = null;
  block.juryVoteComplete = false;
  clearHold(block);
  block.reviewStartMillis = decisionState?.reviewStartMillis ?? block.reviewStartMillis ?? now;
  block.reviewLabelKey = resolveReviewLabelKey(decisionState, deliberationType);
  if (decisionState?.reviewVoteOpen === true && decisionState?.panelProcedure === false) {
    block.refLights = null;
  }
  block.sequence += 1;
}
function enterDecision(block, { decisionState, params, athlete, now }) {
  const refLights = refLightsFromDecisionPayload(decisionState, params);
  const juryCells = Array.isArray(decisionState?.jury) ? decisionState.jury : [];
  const jurySize = juryCells.length;
  const complete = allJurorsVoted(juryCells);
  block.state = "decision";
  block.deliberationType = null;
  block.reviewLabelKey = null;
  block.reviewStartMillis = null;
  block.verdict = null;
  block.reviewedAthlete = athlete ? cloneAthlete(athlete) : null;
  block.refLights = refLights;
  block.reviewedRefLights = cloneRefLights(refLights);
  block.jurySize = jurySize;
  block.juryVoteComplete = complete;
  if (jurySize === 0 || complete) {
    startHold(block, now);
  } else {
    clearHold(block);
  }
  block.sequence += 1;
}
function handleLiftsDone(block) {
  if (block.state === "decision") {
    return;
  }
  if (block.state === "deliberation" && block.verdict !== null) {
    return;
  }
  if (block.state !== "ready") {
    toReady(block);
  }
}
function updateDecisionBlockState(block, {
  messageType,
  normalizedParams = {},
  mergedState = {},
  juryEventType = null,
  resolveAthlete = () => null,
  now = Date.now()
}) {
  expireDecisionBlockIfNeeded(block, now);
  const reportedHold = parseOptionalInt(normalizedParams.decisionBlockHold);
  if (reportedHold !== null && reportedHold > 0) {
    block.holdMs = reportedHold;
  }
  const ds = mergedState.decisionState || normalizedParams.decisionState || null;
  if (messageType === "decision") {
    const eventType = juryEventType || normalizedParams.decisionEventType || null;
    if (eventType === "FULL_DECISION") {
      if (block.state === "deliberation" && block.verdict === null) {
        return;
      }
      const athleteKey = ds?.athleteKey ?? mergedState.currentAthleteKey ?? null;
      const athlete = resolveAthlete(athleteKey, normalizedParams.fullName || mergedState.fullName);
      enterDecision(block, { decisionState: ds, params: normalizedParams, athlete, now });
      return;
    }
    if (eventType === "JURY_UPDATE") {
      if (block.state === "decision" && !block.juryVoteComplete) {
        const juryCells = Array.isArray(ds?.jury) ? ds.jury : [];
        if (juryCells.length > 0) {
          block.jurySize = juryCells.length;
          if (allJurorsVoted(juryCells)) {
            block.juryVoteComplete = true;
            startHold(block, now);
            block.sequence += 1;
          }
        }
      }
      return;
    }
    if (eventType === "START_DELIBERATION" || eventType === "CHALLENGE") {
      const athleteKey = ds?.athleteKey ?? null;
      const athlete = resolveAthlete(athleteKey, normalizedParams.athleteFull || normalizedParams.fullName) || block.reviewedAthlete;
      const reviewedLights = refLightsFromBooleans(ds?.originalRefereeDecisions) || block.refLights;
      enterDeliberation(block, {
        deliberationType: eventType,
        decisionState: ds,
        athlete,
        reviewedLights,
        now
      });
      return;
    }
    if (eventType === "PANEL_VOTE_CALLED" || eventType === "PANEL_VOTE") {
      if (block.state === "deliberation" && block.verdict === null) {
        let changed = false;
        const nextLabel = resolveReviewLabelKey(ds, block.deliberationType);
        if (nextLabel && nextLabel !== block.reviewLabelKey) {
          block.reviewLabelKey = nextLabel;
          changed = true;
        }
        if (ds?.panelProcedure === false && block.refLights !== null) {
          block.refLights = null;
          changed = true;
        }
        if (changed) {
          block.sequence += 1;
        }
      }
      return;
    }
    if (eventType === "JURY_DECISION") {
      const adjudication = normalizedParams.adjudicationDecision || null;
      const waitForAnnouncer = adjudication ? adjudication.waitForAnnouncer === true : parseOptionalBool(normalizedParams.waitForAnnouncer) === true;
      if (waitForAnnouncer) {
        return;
      }
      const good = adjudication ? adjudication.decision : normalizedParams.juryDecision === "GOOD_LIFT" ? true : normalizedParams.juryDecision === "BAD_LIFT" ? false : null;
      if (typeof good !== "boolean") {
        return;
      }
      const athleteKey = adjudication?.athleteKey ?? ds?.athleteKey ?? null;
      const fallbackName = normalizedParams.athleteFull || normalizedParams.fullName || null;
      const resolvedAthlete = resolveAthlete(athleteKey, fallbackName);
      if (block.state !== "deliberation") {
        const reviewedLights = refLightsFromBooleans(
          adjudication?.originalRefereeDecisions ?? ds?.originalRefereeDecisions
        ) || block.refLights;
        block.state = "deliberation";
        block.reviewedAthlete = resolvedAthlete || block.reviewedAthlete;
        block.refLights = reviewedLights;
        block.reviewedRefLights = cloneRefLights(reviewedLights);
        block.deliberationType = null;
        block.reviewLabelKey = null;
        block.juryVoteComplete = false;
      } else if (!block.reviewedAthlete && resolvedAthlete) {
        block.reviewedAthlete = resolvedAthlete;
      }
      block.verdict = {
        good,
        reversal: adjudication?.reversal ?? parseOptionalBool(normalizedParams.juryReversal),
        ruleCode: adjudication?.ruleCode ?? parseOptionalInt(normalizedParams.juryReasonCode),
        newRecord: adjudication?.newRecord === true,
        liftTypeKey: adjudication?.liftTypeKey ?? null,
        attemptNumber: adjudication?.attemptNumber ?? null
      };
      block.reviewStartMillis = null;
      startHold(block, now);
      block.sequence += 1;
      return;
    }
    if (eventType === "JURY_DISPLAY_RESET") {
      if (block.state === "deliberation" && block.verdict === null) {
        block.refLights = cloneRefLights(block.reviewedRefLights);
        block.reviewLabelKey = resolveReviewLabelKey(ds, block.deliberationType);
        block.sequence += 1;
        return;
      }
      toReady(block);
      return;
    }
    return;
  }
  if (messageType === "timer") {
    if (normalizedParams.athleteTimerEventType === "StartTime") {
      if (block.state !== "ready") {
        toReady(block);
      }
      return;
    }
    if (normalizedParams.breakTimerEventType === "BreakStarted") {
      const breakType = String(normalizedParams.breakType || mergedState.breakType || "").toUpperCase();
      if (JURY_BREAK_TYPES.has(breakType)) {
        return;
      }
      if (LIFTS_DONE_BREAK_TYPES.has(breakType)) {
        handleLiftsDone(block);
        return;
      }
      toReady(block);
    }
    return;
  }
  if (messageType === "update") {
    const uiEvent = normalizedParams.uiEvent || "";
    const fopState = String(mergedState.fopState || "").toUpperCase();
    const mode = String(mergedState.mode || "").toUpperCase();
    const breakType = String(mergedState.breakType || "").toUpperCase();
    if (fopState === "INACTIVE" || mode === "WAIT") {
      toReady(block);
      return;
    }
    if (uiEvent === "SwitchGroup" || uiEvent === "InitialSync") {
      if (fopState === "BREAK" && JURY_BREAK_TYPES.has(breakType)) {
        const deliberationType = breakType === "CHALLENGE" ? "CHALLENGE" : "START_DELIBERATION";
        const athlete = resolveAthlete(ds?.athleteKey ?? null, null);
        const reviewedLights = refLightsFromBooleans(ds?.originalRefereeDecisions);
        enterDeliberation(block, {
          deliberationType,
          decisionState: ds,
          athlete,
          reviewedLights,
          now
        });
        return;
      }
      if (fopState === "DECISION_VISIBLE" && ds?.visible === true) {
        const athlete = resolveAthlete(ds?.athleteKey ?? mergedState.currentAthleteKey ?? null, mergedState.fullName);
        enterDecision(block, { decisionState: ds, params: mergedState, athlete, now });
        return;
      }
      if (uiEvent === "SwitchGroup") {
        toReady(block);
      }
      return;
    }
    if (uiEvent === "StartLifting") {
      if (block.state === "deliberation" && block.verdict !== null) {
        return;
      }
      if (block.state !== "ready") {
        toReady(block);
      }
      return;
    }
    if (uiEvent === "GroupDone" || mode === "SESSION_DONE" || uiEvent === "BreakStarted" && LIFTS_DONE_BREAK_TYPES.has(breakType)) {
      handleLiftsDone(block);
      return;
    }
    if (uiEvent === "BreakStarted") {
      if (JURY_BREAK_TYPES.has(breakType)) {
        const deliberationType = breakType === "CHALLENGE" ? "CHALLENGE" : "START_DELIBERATION";
        if (block.state !== "deliberation") {
          const athlete = resolveAthlete(ds?.athleteKey ?? null, null) || block.reviewedAthlete;
          const reviewedLights = refLightsFromBooleans(ds?.originalRefereeDecisions) || block.refLights;
          enterDeliberation(block, {
            deliberationType,
            decisionState: ds,
            athlete,
            reviewedLights,
            now
          });
        } else if (block.verdict === null) {
          const nextLabel = resolveReviewLabelKey(ds, block.deliberationType || deliberationType);
          if (nextLabel && nextLabel !== block.reviewLabelKey) {
            block.reviewLabelKey = nextLabel;
            block.sequence += 1;
          }
        }
        return;
      }
      toReady(block);
      return;
    }
    if (uiEvent === "CeremonyStarted") {
      toReady(block);
    }
  }
}
const JURY_VERDICT_MILLIS = 5e3;
const JURY_REVIEW_LABEL_KEYS = [
  "PublicMsg.JuryDeliberation",
  "PublicMsg.AdjudicationPanelReview",
  "PublicMsg.JuryReview",
  "PublicMsg.JuryRefereeDiscussion",
  "PublicMsg.CHALLENGE",
  "PublicMsg.AdjudicationPanelVote",
  "PublicMsg.JuryVote",
  "JuryDialog.GoodLiftLabel",
  "JuryDialog.BadLiftLabel",
  "Scoreboard.NewRecord",
  "JuryNotification.Reversal",
  "JuryNotification.Confirmed",
  "JuryNotification.PanelReversal",
  "JuryNotification.PanelConfirmed",
  "Jury.StandsAsCalled",
  ...Array.from({ length: 17 }, (_, i) => `Jury.incorrect.${i + 1}`),
  "Referees",
  "Jury",
  "AttemptBoard_lift_attempt_number",
  "AttemptBoard_lift.SNATCH",
  "AttemptBoard_lift.CLEANJERK",
  "Snatch_number",
  "C_and_J_number"
];
const REVIEW_BREAKS = /* @__PURE__ */ new Set(["JURY", "CHALLENGE"]);
const VERDICT_BREAKS = /* @__PURE__ */ new Set(["FIRST_CJ", "GROUP_DONE"]);
const VERDICT_STATES = /* @__PURE__ */ new Set(["DECISION_VISIBLE", "CURRENT_ATHLETE_DISPLAYED"]);
const PANEL_SIZE = 7;
const NONE = Object.freeze({ referees: [], jury: [] });
function upper(value) {
  return String(value ?? "").toUpperCase();
}
function voteCell(vote) {
  if (vote === true) return "white";
  if (vote === false) return "red";
  return "empty";
}
function hasLights(cells) {
  return Array.isArray(cells) && cells.some((cell) => cell !== "empty");
}
function voteCells(votes) {
  const cells = Array.isArray(votes) ? votes.map(voteCell) : [];
  return hasLights(cells) ? cells : [];
}
function refereeLights(cells, singleRef = false) {
  if (!hasLights(cells)) return [];
  const single = singleRef || cells.length === 3 && cells[0] === "empty" && cells[2] === "empty";
  return single ? [cells[1]] : [...cells];
}
function stateCells(cells) {
  return Array.isArray(cells) ? cells.map((cell) => ["white", "red", "voted"].includes(cell) ? cell : "empty") : [];
}
function findSessionAthlete(athletes, athleteKey) {
  if (athleteKey === null || athleteKey === void 0 || athleteKey === "") return null;
  const wanted = String(athleteKey);
  return (athletes || []).find((a) => a && !a.isSpacer && String(a.athleteKey ?? a.key) === wanted) || null;
}
function attemptsOf(athlete) {
  const pick = (list, i) => (Array.isArray(list) ? list[i] : null) || null;
  return [0, 1, 2].map((i) => pick(athlete?.sattempts, i)).concat([0, 1, 2].map((i) => pick(athlete?.cattempts, i)));
}
function lastJudgedLift(athlete) {
  const attempts = attemptsOf(athlete);
  for (let index2 = attempts.length - 1; index2 >= 0; index2--) {
    const status = attempts[index2]?.liftStatus;
    if (status === "good" || status === "bad") return index2;
  }
  return -1;
}
function liftWeight(athlete, index2) {
  const attempt = index2 >= 0 ? attemptsOf(athlete)[index2] : null;
  return String(attempt?.stringValue ?? "").replace(/\D/g, "");
}
function liftIndexOf(liftTypeKey, attemptNumber) {
  const number = Number(attemptNumber);
  if (!Number.isInteger(number) || number < 1 || number > 3) return -1;
  return (upper(liftTypeKey) === "SNATCH" ? 0 : 3) + number - 1;
}
function majority(referees) {
  if (!referees.length) return null;
  const white = referees.filter((cell) => cell === "white").length;
  return referees.length === 1 ? white === 1 : white >= 2;
}
function initialCall(athlete, liftIndex, originalReferees, showJury, initialJury) {
  const lift = athlete?.liftVotes?.[String(liftIndex + 1)] || null;
  const recorded = voteCells(lift?.initial?.referees);
  const recordedJury = voteCells(lift?.initial?.jury);
  const trackedJury = initialJury && String(initialJury.athleteKey) === String(athlete?.athleteKey ?? athlete?.key) ? initialJury.jury : [];
  return {
    referees: refereeLights(recorded.length ? recorded : voteCells(originalReferees)),
    jury: showJury ? [...recordedJury.length ? recordedJury : trackedJury] : []
  };
}
function shownReferees(ds, voting) {
  const cells = stateCells(ds.refs);
  if (voting) return ds.panelProcedure === true ? cells : [];
  return refereeLights(cells, ds.singleRef === true);
}
function reviewUnderWay(fopUpdate, athletes, showJury, breakType) {
  const ds = fopUpdate.decisionState || null;
  const athlete = findSessionAthlete(athletes, ds?.athleteKey);
  if (!athlete) return null;
  const liftIndex = lastJudgedLift(athlete);
  const voting = ds?.reviewVoteOpen === true || ds?.reviewVoteCalled === true;
  const hidden = voting && !showJury;
  const shown = ds?.visible === true ? {
    referees: hidden ? [] : shownReferees(ds, voting),
    jury: showJury ? stateCells(ds.jury) : []
  } : { referees: [], jury: [] };
  if (!voting && !hasLights(shown.jury)) shown.jury = [];
  const initial = initialCall(athlete, liftIndex, ds?.originalRefereeDecisions, showJury, fopUpdate.initialJury);
  if (!voting && !initial.jury.length) initial.jury = shown.jury;
  const revote = voting && !hidden ? {
    // without the seven-person panel only the jurors vote again
    referees: ds.panelProcedure === true ? stateCells(ds.refs) : [],
    jury: showJury ? stateCells(ds.jury) : [],
    round: null,
    labelKey: ds.panelProcedure === true ? "PublicMsg.AdjudicationPanelVote" : "PublicMsg.JuryVote"
  } : null;
  return {
    kind: "review",
    key: `review:${ds?.athleteKey}:${liftIndex}`,
    athleteKey: ds?.athleteKey ?? null,
    athlete,
    liftIndex,
    weight: liftWeight(athlete, liftIndex),
    statusKey: resolveReviewLabelKey(ds, breakType === "CHALLENGE" ? "CHALLENGE" : "START_DELIBERATION"),
    verdict: null,
    referees: shown.referees,
    jury: shown.jury,
    initial,
    revote,
    outcome: majority(initial.referees),
    expiresAt: null
  };
}
function completedVote(lift, adjudication, showJury) {
  const review = lift?.review || null;
  if (review && Number(review.round) > 0) {
    return {
      referees: voteCells(review.referees),
      jury: showJury ? voteCells(review.jury) : [],
      round: Number(review.round),
      labelKey: Number(review.size) === PANEL_SIZE ? "PublicMsg.AdjudicationPanelVote" : "PublicMsg.JuryVote"
    };
  }
  const panelReferees = voteCells(adjudication.refereeVotes);
  if (adjudication.panelDecision === true && panelReferees.length) {
    return {
      referees: panelReferees,
      jury: showJury ? voteCells(adjudication.juryVotes) : [],
      round: null,
      labelKey: "PublicMsg.AdjudicationPanelVote"
    };
  }
  return null;
}
function verdictShown(fopUpdate, athletes, showJury, now, verdictMillis, fopState, breakType) {
  const adjudication = fopUpdate.adjudicationDecision || null;
  if (!adjudication || adjudication.waitForAnnouncer === true || typeof adjudication.decision !== "boolean") {
    return null;
  }
  if (!VERDICT_STATES.has(fopState) && !(fopState === "BREAK" && VERDICT_BREAKS.has(breakType))) return null;
  const receivedAt = Number(fopUpdate.adjudicationDecisionReceivedAt);
  if (!Number.isFinite(receivedAt) || receivedAt <= 0) return null;
  const expiresAt = receivedAt + verdictMillis;
  if (expiresAt <= now) return null;
  const athlete = findSessionAthlete(athletes, adjudication.athleteKey);
  if (!athlete) return null;
  let liftIndex = liftIndexOf(adjudication.liftTypeKey, adjudication.attemptNumber);
  if (liftIndex < 0) liftIndex = lastJudgedLift(athlete);
  const lift = athlete.liftVotes?.[String(liftIndex + 1)] || null;
  const initial = initialCall(athlete, liftIndex, adjudication.originalRefereeDecisions, showJury, fopUpdate.initialJury);
  const revote = completedVote(lift, adjudication, showJury);
  const againstVote = adjudication.againstVote === true;
  const shown = againstVote ? NONE : revote || initial;
  return {
    kind: "verdict",
    key: `verdict:${receivedAt}`,
    athleteKey: adjudication.athleteKey ?? null,
    athlete,
    liftIndex,
    weight: liftWeight(athlete, liftIndex),
    statusKey: null,
    verdict: {
      good: adjudication.decision,
      reversal: typeof adjudication.reversal === "boolean" ? adjudication.reversal : null,
      ruleCode: adjudication.ruleCode ?? null,
      newRecord: adjudication.newRecord === true,
      panel: adjudication.panelDecision === true || Number(lift?.review?.size) === PANEL_SIZE,
      againstVote
    },
    referees: [...shown.referees],
    jury: [...shown.jury],
    initial,
    revote,
    outcome: adjudication.decision,
    expiresAt
  };
}
function buildJuryReview({ fopUpdate, athletes, showJury = false, now = Date.now(), verdictMillis = JURY_VERDICT_MILLIS } = {}) {
  if (!fopUpdate) return null;
  const fopState = upper(fopUpdate.fopState);
  const breakType = upper(fopUpdate.breakType);
  const inBreak = fopState ? fopState === "BREAK" : upper(fopUpdate.mode) === "INTERRUPTION";
  if (inBreak && REVIEW_BREAKS.has(breakType)) {
    return reviewUnderWay(fopUpdate, athletes, showJury, breakType);
  }
  return verdictShown(fopUpdate, athletes, showJury, now, verdictMillis, fopState, breakType);
}
const ATTEMPTED_STATES = /* @__PURE__ */ new Set(["DOWN_SIGNAL_VISIBLE", "DECISION_VISIBLE"]);
function isLiftAttempted(fopUpdate) {
  return ATTEMPTED_STATES.has(upper(fopUpdate?.fopState));
}
function trackDecisionLift(mergedState, existingState, messageType) {
  delete mergedState.decisionLift;
  if (!isLiftAttempted(mergedState)) return;
  if (isLiftAttempted(existingState)) {
    if (existingState.decisionLift) mergedState.decisionLift = existingState.decisionLift;
    return;
  }
  if (messageType === "update" || upper(existingState?.fopState) === "BREAK" || !existingState?.currentAthleteKey) return;
  mergedState.decisionLift = {
    athleteKey: existingState.currentAthleteKey,
    liftIndex: liftIndexOf(existingState.liftTypeKey, existingState.attemptNumber),
    weight: String(existingState.weight ?? "")
  };
}
function trackLastDecision(mergedState, normalizedParams, existingState, messageType) {
  const ds = mergedState.decisionState;
  const inBreak = upper(mergedState.fopState) === "BREAK" && !VERDICT_BREAKS.has(upper(mergedState.breakType));
  const started = messageType === "timer" && normalizedParams?.athleteTimerEventType === "StartTime";
  const newSession = existingState && mergedState.sessionName !== existingState.sessionName;
  const reviewed = ds?.review && ds.review !== "none";
  const previous = existingState?.lastDecision;
  delete mergedState.lastDecision;
  if (!ds || inBreak || started || newSession || reviewed) return;
  const lift = mergedState.decisionLift;
  if (lift?.liftIndex >= 0 && ds.visible === true && ds.down !== true && hasLights(ds.refs)) {
    mergedState.lastDecision = {
      ...lift,
      referees: refereeLights(stateCells(ds.refs), ds.singleRef === true),
      jury: stateCells(ds.jury)
    };
  } else if (previous && (!lift || lift.athleteKey === previous.athleteKey && lift.liftIndex === previous.liftIndex)) {
    mergedState.lastDecision = hasLights(ds.jury) ? { ...previous, jury: stateCells(ds.jury) } : previous;
  }
}
function trackInitialJury(mergedState, normalizedParams, existingState, messageType) {
  const ds = mergedState.decisionState;
  const previous = existingState?.initialJury;
  delete mergedState.initialJury;
  const started = messageType === "timer" && normalizedParams?.athleteTimerEventType === "StartTime";
  const newSession = existingState && mergedState.sessionName !== existingState.sessionName;
  if (!ds || started || newSession || ds.down === true) return;
  const kept = previous && String(previous.athleteKey) === String(ds.athleteKey) ? previous : null;
  if (ds.reviewVoteOpen === true || ds.reviewVoteCalled === true) {
    mergedState.initialJury = { athleteKey: ds.athleteKey, jury: kept?.jury || [], closed: true };
  } else if (!kept?.closed && hasLights(ds.jury) && isJuryComplete(ds.jury)) {
    mergedState.initialJury = { athleteKey: ds.athleteKey, jury: stateCells(ds.jury), closed: false };
  } else if (previous) {
    mergedState.initialJury = previous;
  }
}
function trackStoppedClock(mergedState, normalizedParams, existingState, messageType) {
  const event = messageType === "timer" ? normalizedParams?.athleteTimerEventType : null;
  const newSession = existingState && mergedState.sessionName !== existingState.sessionName;
  const previous = existingState?.stoppedClockMillis;
  delete mergedState.stoppedClockMillis;
  if (event === "StartTime" || newSession) return;
  const stopped = event === "StopTime" && (existingState?.athleteTimerEventType === "StartTime" || upper(mergedState.fopState) === "TIME_STOPPED");
  const millis = stopped ? Number.parseInt(mergedState.athleteMillisRemaining, 10) : previous;
  if (Number.isFinite(millis)) mergedState.stoppedClockMillis = millis;
}
function isJuryComplete(juryCells) {
  return !(juryCells || []).some((cell) => cell !== "white" && cell !== "red");
}
function findDecisionLift(fopUpdate, athletes) {
  if (!isLiftAttempted(fopUpdate)) return null;
  const lift = fopUpdate.decisionLift;
  const athlete = findSessionAthlete(athletes, lift?.athleteKey);
  if (athlete && lift.liftIndex >= 0) return { athlete, liftIndex: lift.liftIndex, weight: lift.weight };
  const reviewed = findSessionAthlete(athletes, fopUpdate.decisionState?.athleteKey);
  const liftIndex = lastJudgedLift(reviewed);
  return reviewed && liftIndex >= 0 ? { athlete: reviewed, liftIndex, weight: liftWeight(reviewed, liftIndex) } : null;
}
function buildJuryReviewLabels(translations) {
  const labels = {};
  for (const key of JURY_REVIEW_LABEL_KEYS) {
    if (translations?.[key]) labels[key] = translations[key];
  }
  return labels;
}
function formatJuryRule(ruleCode, labels = {}) {
  if (ruleCode === 0) return labels["Jury.StandsAsCalled"] || "Jury.StandsAsCalled";
  const code = Number(ruleCode);
  if (ruleCode === null || ruleCode === void 0 || !Number.isInteger(code) || code < 1) return "";
  const text = labels[`Jury.incorrect.${code}`];
  return text ? `${code} - ${text}` : String(code);
}
function formatLiftLabel(liftIndex, labels = {}) {
  if (!(liftIndex >= 0 && liftIndex <= 5)) return "";
  const number = liftIndex % 3 + 1;
  const snatch = liftIndex < 3;
  const fill = (template2, ...args) => String(template2).replace(/\{(\d+)\}/g, (m, i) => args[i] ?? m);
  const template = labels.AttemptBoard_lift_attempt_number;
  const lift = labels[snatch ? "AttemptBoard_lift.SNATCH" : "AttemptBoard_lift.CLEANJERK"];
  if (template && lift) return fill(template, number, lift);
  const legacy = labels[snatch ? "Snatch_number" : "C_and_J_number"];
  return legacy ? fill(legacy, number) : `${snatch ? "Snatch" : "C&J"} #${number}`;
}
function formatJuryReview(review, labels = {}) {
  if (!review) return null;
  const t = (key) => key ? labels[key] || key : "";
  const verdict = review.verdict;
  let verdictText = "";
  let reversalText = "";
  if (verdict) {
    verdictText = t(!verdict.good ? "JuryDialog.BadLiftLabel" : verdict.newRecord ? "Scoreboard.NewRecord" : "JuryDialog.GoodLiftLabel");
    if (verdict.reversal === true) {
      reversalText = t(verdict.panel ? "JuryNotification.PanelReversal" : "JuryNotification.Reversal");
    } else if (verdict.reversal === false) {
      reversalText = t(verdict.panel ? "JuryNotification.PanelConfirmed" : "JuryNotification.Confirmed");
    }
  }
  return {
    status: t(review.statusKey),
    verdict: verdictText,
    verdictClass: verdict ? verdict.good ? "good" : "fail" : "",
    reversal: reversalText,
    rule: verdict ? formatJuryRule(verdict.ruleCode, labels) : "",
    attempt: formatLiftLabel(review.liftIndex, labels),
    revote: review.revote ? t(review.revote.labelKey) : "",
    referees: t("Referees"),
    jury: t("Jury")
  };
}
const RESOURCE_RETRY_POLL_MS = 1e3;
const RESOURCE_RETRY_BASE_MS = 1e4;
const RESOURCE_RETRY_MAX_BACKOFF_MS = 3e4;
const RESOURCE_MAX_RETRIES = 12;
function parseOptionalMillis(value) {
  if (value === void 0 || value === null || value === "") {
    return null;
  }
  const parsed = parseInt(value, 10);
  return Number.isNaN(parsed) ? null : parsed;
}
function formatTimerMillis(value) {
  const millis = Math.max(0, parseOptionalMillis(value) ?? 0);
  const totalSeconds = Math.ceil(millis / 1e3);
  const minutes = Math.floor(totalSeconds / 60);
  const seconds = String(totalSeconds % 60).padStart(2, "0");
  return `${minutes}:${seconds}`;
}
const JURY_EVENT_TYPES = /* @__PURE__ */ new Set(["JURY_UPDATE", "PANEL_VOTE_CALLED", "PANEL_VOTE", "JURY_DISPLAY_RESET"]);
const LEGACY_DECISION_FIELDS = ["decisionEventType", "d1", "d2", "d3", "decision", "decisionsVisible", "down"];
function localeBaseLanguage(locale) {
  const match = String(locale || "").match(/^([^-_]+)[-_]/);
  return match ? match[1] : null;
}
const REFRESH_EVENTS = {
  database: "database:received",
  translations_zip: "translations_loaded",
  flags_zip: "flags_loaded",
  logos_zip: "logos_loaded",
  pictures_zip: "pictures_loaded",
  gamx_zip: "gamx_loaded"
};
const ATHLETE_TIMER_FIELDS = [
  "athleteTimerEventType",
  "athleteMillisRemaining",
  "athleteStartTimeMillis",
  "athleteInitialWarningMillis",
  "athleteFinalWarningMillis",
  "timeAllowed"
];
const EXPLICIT_ATHLETE_TIMER_EVENTS = /* @__PURE__ */ new Set(["SetTime", "StartTime", "StopTime"]);
function hasOwn(object, field) {
  return Object.prototype.hasOwnProperty.call(object || {}, field);
}
function isIncomingBreakState(params = {}) {
  const fopState = String(params?.fopState || "").toUpperCase();
  const mode = String(params?.mode || "").toUpperCase();
  const breakFlag = params?.break === true || params?.break === "true";
  return fopState === "BREAK" || mode.startsWith("LIFT_COUNTDOWN") || breakFlag;
}
function isCurrentAthleteUpdate(params = {}) {
  return params?.uiEvent === "LiftingOrderUpdated" || hasOwn(params, "currentAthleteKey");
}
function isDisplayedCurrentAthleteState(state = {}) {
  const fopState = String(state?.fopState || "").toUpperCase();
  const mode = String(state?.mode || "").toUpperCase();
  return !isIncomingBreakState(state) && mode === "CURRENT_ATHLETE" && (fopState === "CURRENT_ATHLETE_DISPLAYED" || fopState === "TIME_RUNNING" || fopState === "TIME_STOPPED");
}
function hasDecisionSignal(state = {}) {
  return Boolean(state?.decisionEventType) || state?.down === "true" || state?.down === true || state?.decisionsVisible === "true" || state?.decisionsVisible === true;
}
function preserveAthleteTimerUnlessExplicit(mergedState, normalizedParams, existingState, messageType) {
  if (messageType === "timer" && EXPLICIT_ATHLETE_TIMER_EVENTS.has(normalizedParams?.athleteTimerEventType)) {
    return;
  }
  const hasIncomingAthleteTimerField = ATHLETE_TIMER_FIELDS.some((field) => hasOwn(normalizedParams, field));
  if (!hasIncomingAthleteTimerField) {
    return;
  }
  for (const field of ATHLETE_TIMER_FIELDS) {
    if (hasOwn(existingState, field)) {
      mergedState[field] = existingState[field];
    } else {
      delete mergedState[field];
    }
  }
}
function clearStaleDecisionForExplicitAthleteTimer(mergedState, normalizedParams, messageType) {
  if (messageType !== "timer") {
    return;
  }
  const athleteEvent = normalizedParams?.athleteTimerEventType;
  if (athleteEvent !== "StartTime") {
    return;
  }
  for (const field of [...LEGACY_DECISION_FIELDS, "juryEventType", "adjudicationDecision", "adjudicationDecisionReceivedAt"]) {
    if (!hasOwn(normalizedParams, field)) {
      delete mergedState[field];
    }
  }
}
function mergeDecisionStateAndAdjudication(mergedState, normalizedParams, existingState, now) {
  const incoming = normalizedParams?.decisionState;
  const existing = existingState?.decisionState;
  if (incoming && existing && Number.isFinite(Number(incoming.sequence)) && Number.isFinite(Number(existing.sequence)) && Number(incoming.sequence) < Number(existing.sequence)) {
    mergedState.decisionState = existing;
  }
  if (normalizedParams?.adjudicationDecision) {
    mergedState.adjudicationDecisionReceivedAt = now;
  }
}
function clearStaleDecisionForCurrentAthleteUpdate(mergedState, normalizedParams, messageType) {
  if (messageType !== "update") {
    return;
  }
  if (!isCurrentAthleteUpdate(normalizedParams) || isIncomingBreakState(normalizedParams)) {
    return;
  }
  for (const field of LEGACY_DECISION_FIELDS) {
    if (!hasOwn(normalizedParams, field)) {
      delete mergedState[field];
    }
  }
}
function updateAthleteTimerDisplayReadiness(mergedState, normalizedParams, existingState, messageType) {
  if (messageType === "decision" && hasDecisionSignal(normalizedParams)) {
    mergedState.athleteTimerDisplayReady = false;
    return;
  }
  if (messageType === "update") {
    if (isIncomingBreakState(normalizedParams)) {
      mergedState.athleteTimerDisplayReady = false;
      return;
    }
    if (isCurrentAthleteUpdate(normalizedParams)) {
      mergedState.athleteTimerDisplayReady = true;
    }
    return;
  }
  if (messageType !== "timer") {
    return;
  }
  const athleteEvent = normalizedParams?.athleteTimerEventType;
  if (athleteEvent === "StartTime") {
    mergedState.athleteTimerDisplayReady = true;
  } else if (athleteEvent === "SetTime") {
    mergedState.athleteTimerDisplayReady = isDisplayedCurrentAthleteState(mergedState) && !hasDecisionSignal(mergedState);
  } else if (athleteEvent === "StopTime") {
    mergedState.athleteTimerDisplayReady = !isIncomingBreakState(mergedState) && existingState?.athleteTimerDisplayReady !== false;
  }
}
function snapshotStoppedAthleteTimerIfNeeded(mergedState, normalizedParams, existingState, now, messageType) {
  if (messageType !== "timer" || normalizedParams?.athleteTimerEventType !== "StopTime") {
    return;
  }
  const athleteStartMillis = parseOptionalMillis(mergedState?.athleteStartTimeMillis) ?? parseOptionalMillis(existingState?.athleteStartTimeMillis);
  const mergedRemainingMillis = parseOptionalMillis(mergedState?.athleteMillisRemaining);
  if (athleteStartMillis === null || athleteStartMillis <= 0 || mergedRemainingMillis === null || mergedRemainingMillis <= 0) {
    return;
  }
  const hasReportedRemaining = Object.prototype.hasOwnProperty.call(normalizedParams, "athleteMillisRemaining");
  const reportedRemainingMillis = parseOptionalMillis(normalizedParams?.athleteMillisRemaining);
  const existingRemainingMillis = parseOptionalMillis(existingState?.athleteMillisRemaining);
  const missingReportedRemaining = !hasReportedRemaining || reportedRemainingMillis === null;
  const looksLikePreservedStartSnapshot = existingRemainingMillis !== null && reportedRemainingMillis !== null && reportedRemainingMillis >= existingRemainingMillis;
  if (!missingReportedRemaining && !looksLikePreservedStartSnapshot) {
    return;
  }
  const elapsedRemainingMillis = Math.max(0, athleteStartMillis + mergedRemainingMillis - now);
  if (elapsedRemainingMillis < mergedRemainingMillis) {
    mergedState.athleteMillisRemaining = String(elapsedRemainingMillis);
  }
}
function clearNonRunningAthleteStartTime(mergedState, normalizedParams, messageType) {
  if (messageType !== "timer") {
    return;
  }
  const athleteEvent = normalizedParams?.athleteTimerEventType;
  if (athleteEvent === "SetTime" || athleteEvent === "StopTime") {
    mergedState.athleteStartTimeMillis = null;
  }
}
function deriveLegacyAthleteWarningThresholds(duration) {
  if (duration === 12e4) {
    return { athleteInitialWarningMillis: 9e4, athleteFinalWarningMillis: 3e4 };
  }
  if (duration === 6e4) {
    return { athleteInitialWarningMillis: -1, athleteFinalWarningMillis: 3e4 };
  }
  return { athleteInitialWarningMillis: null, athleteFinalWarningMillis: null };
}
function buildBroadcastDebounceKey(message) {
  const fopName = message.fop || "global";
  if (message.type === "timer") {
    const timer = message.timer || {};
    const breakTimer = message.breakTimer || {};
    const signature = [
      "timer",
      message.displayMode || "",
      timer.state || "",
      breakTimer.state || timer.breakState || "",
      timer.timeRemaining ?? "",
      breakTimer.timeRemaining ?? timer.breakRemaining ?? ""
    ].join(":");
    return { fopName, eventType: signature, debounceKey: `${fopName}-${signature}` };
  }
  if (message.type === "decision") {
    const decision = message.decision || {};
    const signature = [
      "decision",
      message.displayMode || "",
      decision.type || "",
      decision.visible ? "1" : "0",
      decision.down ? "1" : "0",
      decision.ref1 || "",
      decision.ref2 || "",
      decision.ref3 || "",
      decision.juryDecision || "",
      decision.juryReversal || ""
    ].join(":");
    return { fopName, eventType: signature, debounceKey: `${fopName}-${signature}` };
  }
  const eventType = message.data?.uiEvent || message.data?.decisionEventType || message.data?.athleteTimerEventType || message.data?.breakTimerEventType || message.type || "unknown";
  return { fopName, eventType, debounceKey: `${fopName}-${eventType}` };
}
function shouldDebounceBroadcast(message) {
  if (message.type === "decision") {
    return false;
  }
  if (message.data?.decisionEventType) {
    return false;
  }
  return true;
}
function restoreBreakStartTimeIfNeeded(mergedState, existingState, now) {
  const reportedBreakStartMillis = parseOptionalMillis(mergedState?.breakStartTimeMillis ?? mergedState?.breakStartTime);
  const existingBreakStartMillis = parseOptionalMillis(existingState?.breakStartTimeMillis ?? existingState?.breakStartTime);
  const breakRemainingMillis = parseOptionalMillis(mergedState?.breakMillisRemaining);
  if (breakRemainingMillis === null || breakRemainingMillis <= 0) {
    return;
  }
  const breakEvent = String(mergedState?.breakTimerEventType || "").toLowerCase();
  const athleteEvent = String(mergedState?.athleteTimerEventType || "");
  const fopState = String(mergedState?.fopState || "").toUpperCase();
  const mode = String(mergedState?.mode || "").toUpperCase();
  const breakPaused = breakEvent.includes("pause") || breakEvent === "breakpaused";
  const athleteTimerStarting = athleteEvent === "StartTime";
  const isCeremony = mode === "CEREMONY";
  const isSessionDone = mode === "SESSION_DONE";
  const inBreakState = !breakPaused && !athleteTimerStarting && !isCeremony && (fopState === "BREAK" || breakEvent.includes("start") || breakEvent === "breakstarted" || isSessionDone);
  const explicitBreakStart = breakEvent.includes("start") || breakEvent === "breakstarted";
  const continuingBreak = inBreakState && isIncomingBreakState(existingState);
  if (continuingBreak && !explicitBreakStart && existingBreakStartMillis !== null && existingBreakStartMillis > 0) {
    mergedState.breakStartTimeMillis = String(existingBreakStartMillis);
    return;
  }
  if (reportedBreakStartMillis !== null && reportedBreakStartMillis > 0) {
    return;
  }
  if (inBreakState) {
    mergedState.breakStartTimeMillis = String(now);
  }
}
function updateBreakEndTime(mergedState, normalizedParams, existingState, now, messageType) {
  const indefinite = mergedState.indefiniteBreak === true || mergedState.indefiniteBreak === "true";
  const breakTimerEvent = mergedState.breakTimerEventType;
  if (!isIncomingBreakState(mergedState) || indefinite || breakTimerEvent && breakTimerEvent !== "BreakStarted") {
    delete mergedState.breakEndTimeMillis;
    return;
  }
  const start = parseOptionalMillis(mergedState.breakStartTimeMillis);
  const remaining = parseOptionalMillis(mergedState.breakMillisRemaining);
  if (start === null || remaining === null) {
    return;
  }
  if (messageType === "timer" && normalizedParams.breakTimerEventType === "BreakStarted") {
    mergedState.breakEndTimeMillis = start + remaining;
  } else if (start === parseOptionalMillis(existingState.breakStartTimeMillis) && mergedState.breakType === existingState.breakType && existingState.breakEndTimeMillis != null) {
    mergedState.breakEndTimeMillis = existingState.breakEndTimeMillis;
  } else if (messageType === "update" && hasOwn(normalizedParams, "breakMillisRemaining")) {
    mergedState.breakEndTimeMillis = now + remaining;
  }
}
class CompetitionHub extends EventEmitter {
  constructor() {
    super();
    this.databaseState = null;
    this.fopUpdates = {};
    this.decisionBlocks = {};
    this.fopSessionStatus = {};
    this.state = null;
    this.isLoadingDatabase = false;
    this.lastDatabaseLoad = 0;
    this.databaseRequested = 0;
    this.subscribers = /* @__PURE__ */ new Set();
    this.metrics = {
      activeClients: 0,
      messagesReceived: 0,
      messagesBroadcast: 0
    };
    this.lastDatabaseChecksum = null;
    this._hasConfirmedFops = false;
    this.flagsLoaded = false;
    this.logosLoaded = false;
    this.picturesLoaded = false;
    this.gamxLoaded = false;
    this.flagsReady = false;
    this.logosReady = false;
    this.picturesReady = false;
    this.gamxReady = false;
    this.translationsReady = false;
    this.databaseAthleteIndex = /* @__PURE__ */ new Map();
    this.databaseTeamMap = /* @__PURE__ */ new Map();
    this._localUrlPrefix = "/local";
    this._localFilesDir = null;
    this._fopVersions = {};
    this._protocolError = null;
    this._requestResourcesCallback = null;
    this._pendingResources = /* @__PURE__ */ new Map();
    this._resourceRetryTimer = null;
    this.lastBroadcastTime = {};
    this.broadcastDebounceMs = 100;
    this.translations = {};
    this.lastTranslationsChecksum = null;
    logLearningModeStatus();
    logger.log("[Hub] Competition Hub initialized");
  }
  /**
   * Get the most recent protocol error, if any.
   * @returns {object|null}
   */
  getProtocolError() {
    return this._protocolError;
  }
  /**
   * Record a protocol error and emit a hub event for UIs.
   * @param {object} params
   * @param {string} params.reason
   * @param {string|null} [params.received]
   * @param {string|null} [params.minimum]
   * @param {string} [params.source] - 'text' | 'binary' | other
   */
  reportProtocolError({ reason, received = null, minimum = null, source = "text" } = {}) {
    if (!reason || typeof reason !== "string") {
      return;
    }
    this._protocolError = {
      timestamp: Date.now(),
      received,
      minimum,
      reason,
      source
    };
    this.emit("protocol_error", this._protocolError);
  }
  /**
   * Clear the protocol error latch once we receive a valid frame.
   */
  clearProtocolError() {
    if (!this._protocolError) {
      return;
    }
    this._protocolError = null;
    this.emit("protocol_ok", { timestamp: Date.now() });
  }
  /**
   * Configure base directory for local assets written from OWLCMS ZIP payloads
   * @param {object} params
   * @param {string} params.localFilesDir - Absolute or relative path to base local directory
   */
  setLocalFilesDir({ localFilesDir } = {}) {
    if (localFilesDir && typeof localFilesDir === "string") {
      this._localFilesDir = path.resolve(localFilesDir);
    }
  }
  /**
   * Get configured local files directory (defaults to ./local)
   * @returns {string}
   */
  getLocalFilesDir() {
    return this._localFilesDir || path.join(process.cwd(), "local");
  }
  /**
   * Configure URL prefix for serving local assets (default /local)
   * @param {object} params
   * @param {string} params.prefix - URL path prefix such as '/static/local'
   */
  setLocalUrlPrefix({ prefix } = {}) {
    if (prefix && typeof prefix === "string") {
      this._localUrlPrefix = prefix;
    }
  }
  /**
   * Get configured URL prefix for local assets (defaults to /local)
   * @returns {string}
   */
  getLocalUrlPrefix() {
    return this._localUrlPrefix || "/local";
  }
  /**
   * Set callback for requesting resources from OWLCMS
   * Called by websocket-server during initialization to inject requestResources
   * @param {Function} callback - Function that sends resource request to OWLCMS
   */
  setRequestResourcesCallback(callback) {
    this._requestResourcesCallback = callback;
    if (callback && this._hasActivePendingResources()) this._ensureResourceRetryLoop();
  }
  /**
   * Request resources from OWLCMS and register them for retry until fulfilled.
   * This is the non-blocking path used by startup/preload callers; plugin
   * rendering uses requestPluginPreconditions() when it must wait for delivery.
   * @param {Array<string>} resources
   * @param {object} [options] - Optional transport metadata for logs/428 reason
   * @returns {boolean} true if the request was sent on the active connection
   */
  requestResources(resources = [], options = {}) {
    if (!Array.isArray(resources) || resources.length === 0) return false;
    this._trackPendingResources(resources, options);
    if (!this._requestResourcesCallback) {
      logger.error("[Hub] Cannot request resources - callback not set");
      return false;
    }
    const toSend = options.refresh === true ? resources : resources.filter((r) => !this._isRequestInFlight(r));
    if (toSend.length === 0) return true;
    const sent = this._requestResourcesCallback(toSend, options);
    if (sent) this._markRequested(toSend);
    return sent;
  }
  /**
   * Queue the base resources needed for a usable tracker session.
   *
   * OWLCMS already sends database/translations/flags once at socket startup.
   * We queue base resources here so that automatic startup frames can fulfill
   * them without us immediately duplicating the startup send. If a resource
   * still has not arrived after the normal retry delay, the pending-resource
   * loop sends the 428-style request.
   *
   * Optional plugin resources remain lazy and are requested through
   * ensurePluginPreconditions() when a plugin declares them.
   * @returns {boolean} true if resources were queued, false if everything is ready
   */
  requestStartupResources() {
    const missing = this.getMissingPreconditions();
    if (missing.length === 0) return false;
    this._trackPendingResources(missing, {
      message: "Precondition Required: Startup resources needed",
      reason: "startup_preconditions",
      logLabel: "startup resources"
    });
    this._markRequested(missing);
    return true;
  }
  /**
   * Start latch: the tracker cannot run until the database and the translations have arrived.
   *
   * Called when answering an OWLCMS message. The first answer asks for the missing startup resources (428); later
   * answers do not ask again while the request is outstanding (202 waiting), so OWLCMS sends each resource once. The
   * retry loop asks again if a resource does not arrive.
   *
   * @returns {{ready: boolean, request: string[], waitingFor: string[]}} request: resources to ask for in this answer
   */
  startupLatch() {
    const waitingFor = this.getMissingPreconditions();
    if (waitingFor.length === 0) {
      return { ready: true, request: [], waitingFor };
    }
    const request = waitingFor.filter((r) => !this._isRequestInFlight(r));
    this._markRequested(request);
    return { ready: false, request, waitingFor };
  }
  /**
   * Wait for database to be ready (handles JSON, binary, or empty+binary sequences)
   * Returns immediately if database exists and is not loading
   * Otherwise waits for 'database:ready' event
   * @param {number} timeoutMs - Maximum time to wait (default 10000ms)
   * @returns {Promise<object>} The database state
   */
  async waitForDatabase(timeoutMs = 1e4) {
    if (this.databaseState && !this.isLoadingDatabase) {
      return this.databaseState;
    }
    return new Promise((resolve, reject) => {
      const timeout = setTimeout(() => {
        this.removeListener("database:ready", onReady);
        reject(new Error(`Database not ready after ${timeoutMs}ms`));
      }, timeoutMs);
      const onReady = () => {
        clearTimeout(timeout);
        resolve(this.databaseState);
      };
      this.once("database:ready", onReady);
    });
  }
  /**
   * Main handler for OWLCMS WebSocket messages
   * @param {Object} params - The message payload
   * @param {string} messageType - The WebSocket message type: 'update', 'timer', 'decision'
   */
  handleOwlcmsMessage(params, messageType = "update") {
    this.metrics.messagesReceived++;
    try {
      if (this.isLoadingDatabase) {
        logger.log("[Hub] Database load in progress, deferring update");
        return { accepted: false, reason: "database_loading", retry: true };
      }
      const fopName = params.fop || params.fopName || "A";
      this._hasConfirmedFops = true;
      const normalizedParams = this._sanitizeInboundPayload(params);
      const juryEventType = messageType === "decision" && JURY_EVENT_TYPES.has(normalizedParams.decisionEventType) ? normalizedParams.decisionEventType : null;
      if (juryEventType) {
        for (const field of LEGACY_DECISION_FIELDS) {
          delete normalizedParams[field];
        }
        normalizedParams.juryEventType = juryEventType;
      }
      const isTimerOrDecision = messageType === "timer" || messageType === "decision";
      const now = Date.now();
      const prevDataUpdate = this.fopUpdates[fopName]?.lastDataUpdate || now;
      const existingState = this.fopUpdates[fopName] || {};
      const oldKey = existingState.currentAthleteKey;
      const newKey = normalizedParams.currentAthleteKey;
      logger.debug(`[Hub] currentAthleteKey transition for FOP ${fopName}: ${oldKey} -> ${newKey} (exists in update: ${normalizedParams.hasOwnProperty("currentAthleteKey")})`);
      let mergedState;
      if (isTimerOrDecision) {
        mergedState = {
          ...existingState,
          ...normalizedParams,
          lastUpdate: now,
          lastDataUpdate: prevDataUpdate,
          // Don't update lastDataUpdate for timer/decision
          fop: fopName
        };
      } else {
        const timerFields = [
          "athleteTimerEventType",
          "athleteMillisRemaining",
          "athleteStartTimeMillis",
          "athleteInitialWarningMillis",
          "athleteFinalWarningMillis",
          "breakTimerEventType",
          "breakMillisRemaining",
          "breakStartTimeMillis",
          "timeAllowed"
        ];
        const decisionFields = [
          "decisionEventType",
          "d1",
          "d2",
          "d3",
          "decisionsVisible",
          "down",
          "juryEventType",
          "decisionState",
          "adjudicationDecision",
          "adjudicationDecisionReceivedAt"
        ];
        mergedState = {
          ...normalizedParams,
          lastUpdate: now,
          lastDataUpdate: now,
          fop: fopName
        };
        for (const field of timerFields) {
          if (!(field in normalizedParams) && field in existingState) {
            mergedState[field] = existingState[field];
          }
        }
        for (const field of decisionFields) {
          if (!(field in normalizedParams) && field in existingState) {
            mergedState[field] = existingState[field];
          }
        }
      }
      if (messageType === "timer" && normalizedParams.athleteTimerEventType === "StopTime" && existingState?.athleteTimerEventType === "StopTime" && parseOptionalMillis(normalizedParams.athleteMillisRemaining) === parseOptionalMillis(existingState.athleteMillisRemaining)) {
        logger.debug(`[Hub] Ignoring redundant StopTime for FOP ${fopName} (already stopped)`);
        return { accepted: true, suppressed: "duplicate_stop" };
      }
      mergeDecisionStateAndAdjudication(mergedState, normalizedParams, existingState, now);
      trackDecisionLift(mergedState, existingState, messageType);
      trackLastDecision(mergedState, normalizedParams, existingState, messageType);
      trackInitialJury(mergedState, normalizedParams, existingState, messageType);
      preserveAthleteTimerUnlessExplicit(mergedState, normalizedParams, existingState, messageType);
      clearStaleDecisionForExplicitAthleteTimer(mergedState, normalizedParams, messageType);
      clearStaleDecisionForCurrentAthleteUpdate(mergedState, normalizedParams, messageType);
      updateAthleteTimerDisplayReadiness(mergedState, normalizedParams, existingState, messageType);
      snapshotStoppedAthleteTimerIfNeeded(mergedState, normalizedParams, existingState, now, messageType);
      clearNonRunningAthleteStartTime(mergedState, normalizedParams, messageType);
      trackStoppedClock(mergedState, normalizedParams, existingState, messageType);
      restoreBreakStartTimeIfNeeded(mergedState, existingState, now);
      updateBreakEndTime(mergedState, normalizedParams, existingState, now, messageType);
      this._applyAthleteWarningFallbacks(mergedState);
      this.fopUpdates[fopName] = mergedState;
      this._incrementFopVersion(fopName);
      this._rebuildDerivedState(fopName);
      this._mergeSessionAthletesIntoDatabase(fopName);
      const block = this._getOrCreateDecisionBlock(fopName);
      updateDecisionBlockState(block, {
        messageType,
        normalizedParams,
        mergedState,
        juryEventType,
        resolveAthlete: (athleteKey, fallbackName) => this._resolveDecisionBlockAthlete(fopName, athleteKey, fallbackName, mergedState),
        now
      });
      const decisionBlock = snapshotDecisionBlock(block, now);
      mergedState.decisionBlock = decisionBlock;
      mergedState.currentAthleteAgeGroups = this._resolveAthleteAgeGroups(mergedState.currentAthleteKey, mergedState);
      this.updateSessionStatus(fopName, normalizedParams);
      const competitionState = this.parseOwlcmsUpdate(normalizedParams);
      this.state = {
        ...this.state,
        ...competitionState,
        lastUpdate: Date.now()
      };
      if (messageType === "timer") {
        const { timer: athleteTimer, breakTimer } = extractTimers(mergedState);
        const decision = extractDecisionState(mergedState);
        const { displayMode } = computeDisplayMode(athleteTimer, breakTimer, decision);
        const timerEventType = normalizedParams.athleteTimerEventType || normalizedParams.breakTimerEventType || "timer";
        const timerPayload = {
          state: athleteTimer.state,
          timeRemaining: athleteTimer.timeRemaining,
          startTime: parseInt(normalizedParams.athleteStartTimeMillis || 0),
          duration: athleteTimer.duration,
          initialWarningMillis: athleteTimer.initialWarningMillis,
          finalWarningMillis: athleteTimer.finalWarningMillis,
          visible: athleteTimer.visible,
          breakState: breakTimer.state,
          breakRemaining: breakTimer.timeRemaining,
          breakVisible: breakTimer.visible
        };
        if (timerEventType === "StartTime") {
          logger.info(`[Hub] Timer started ${fopName}`);
        } else if (timerEventType === "StopTime") {
          const serverLocalTime = normalizedParams.serverLocalTime ? `, serverLocalTime=${normalizedParams.serverLocalTime}` : "";
          logger.info(`[Hub] Timer Stopped ${fopName} at ${formatTimerMillis(timerPayload.timeRemaining)} (${timerPayload.timeRemaining}ms remaining${serverLocalTime})`);
        }
        this.broadcast({ type: "timer", fop: fopName, data: mergedState, timer: timerPayload, breakTimer, displayMode, decisionBlock, timestamp: Date.now() });
        this.emit("timer", { fop: fopName, data: mergedState, timer: timerPayload, breakTimer, displayMode, decisionBlock, timestamp: Date.now() });
      } else if (messageType === "decision") {
        const { timer: athleteTimer, breakTimer } = extractTimers(mergedState);
        const decision = extractDecisionState(mergedState);
        const { displayMode } = computeDisplayMode(athleteTimer, breakTimer, decision);
        const decisionEventType = normalizedParams.decisionEventType || "decision";
        const decisionPayload = {
          type: juryEventType || decision.type,
          ref1: decision.ref1,
          ref2: decision.ref2,
          ref3: decision.ref3,
          visible: decision.visible,
          down: decision.down,
          isSingleReferee: decision.isSingleReferee,
          athleteName: normalizedParams.fullName || null,
          attemptNumber: normalizedParams.attemptNumber || null,
          juryDecision: normalizedParams.juryDecision || null,
          juryReversal: normalizedParams.juryReversal || null,
          juryReasonCode: normalizedParams.juryReasonCode || null,
          waitForAnnouncer: normalizedParams.waitForAnnouncer || null,
          recordKind: normalizedParams.recordKind || null,
          recordMessage: normalizedParams.recordMessage || null,
          actualLift: normalizedParams.actualLift || null,
          athleteFull: normalizedParams.athleteFull || null,
          athleteAbbreviated: normalizedParams.athleteAbbreviated || null,
          decisionState: decision.decisionState,
          adjudicationDecision: normalizedParams.adjudicationDecision || null
        };
        if (decisionEventType === "FULL_DECISION") {
          logger.info(`[Hub] Decision ${fopName}: ${decisionPayload.type} ref1=${decisionPayload.ref1} ref2=${decisionPayload.ref2} ref3=${decisionPayload.ref3}`);
        }
        this.broadcast({ type: "decision", fop: fopName, data: mergedState, decision: decisionPayload, displayMode, decisionBlock, timestamp: Date.now() });
        this.emit("decision", { fop: fopName, data: mergedState, decision: decisionPayload, displayMode, decisionBlock, timestamp: Date.now() });
      } else {
        this.broadcast({
          type: "fop_update",
          fop: fopName,
          data: mergedState,
          timestamp: Date.now()
        });
        this.emit("fop_update", {
          fop: fopName,
          data: mergedState,
          timestamp: Date.now()
        });
      }
      if (!this.databaseState || !this.databaseState.athletes || this.databaseState.athletes.length === 0) {
        logger.log(`[Hub] Database not yet received, requesting from OWLCMS (update was still processed)`);
        this.databaseRequested = Date.now();
        this._trackPendingResources(["database"]);
        return {
          accepted: false,
          needsData: true,
          reason: "missing_database",
          missing: ["database"]
        };
      }
      const eventType = normalizedParams.uiEvent || normalizedParams.decisionEventType || normalizedParams.athleteTimerEventType || normalizedParams.breakTimerEventType || "unknown";
      logger.debug(`[Hub] Update processed: ${eventType} for FOP ${fopName}`);
      return { accepted: true };
    } catch (error) {
      logger.error("[Hub] Error processing OWLCMS update:", error);
      return { accepted: false, reason: "processing_error", error: error.message };
    }
  }
  /**
   * Handler for full competition database from OWLCMS
   */
  handleFullCompetitionData(params) {
    this.metrics.messagesReceived++;
    const hadDatabase = this.databaseState && this.databaseState.athletes && this.databaseState.athletes.length > 0;
    try {
      const incomingChecksum = params?.databaseChecksum || params?.checksum || null;
      if (incomingChecksum && this.lastDatabaseChecksum && incomingChecksum === this.lastDatabaseChecksum) {
        logger.log(`[Hub] Database checksum ${incomingChecksum} matches current state, skipping reload`);
        this.databaseRequested = 0;
        this.lastDatabaseLoad = Date.now();
        this.emit("database:received", { cached: true });
        return { accepted: true, reason: "duplicate_checksum", cached: true };
      }
      if (this.isLoadingDatabase) {
        const timeSinceStart = Date.now() - this.isLoadingDatabase;
        logger.log(`[Hub] Database load already in progress (${Math.round(timeSinceStart / 1e3)}s), rejecting duplicate`);
        return { accepted: false, reason: "already_loading" };
      }
      if (!incomingChecksum) {
        const timeSinceLastLoad = Date.now() - this.lastDatabaseLoad;
        if (this.lastDatabaseLoad > 0 && timeSinceLastLoad < 2e3) {
          logger.log(`[Hub] Database was loaded ${Math.round(timeSinceLastLoad)}ms ago (no checksum provided), accepting but skipping duplicate load`);
          this.emit("database:received", { cached: true });
          return { accepted: true, reason: "duplicate_skipped", cached: true };
        }
      }
      this.isLoadingDatabase = Date.now();
      logger.log("[Hub] Processing full competition data");
      const fullState = this.parseFullCompetitionData(params);
      if (!fullState || typeof fullState !== "object") {
        logger.error("[Hub] Failed to parse competition data - result is not an object");
        return { accepted: false, reason: "invalid_data_structure" };
      }
      const hasCompetitionInfo = fullState.competition && typeof fullState.competition === "object";
      const hasAthletes = Array.isArray(fullState.athletes) && fullState.athletes.length > 0;
      if (!hasCompetitionInfo && !hasAthletes) {
        logger.error("[Hub] Failed to parse competition data - no valid competition info or athletes found");
        logger.error("[Hub] Parsed result:", JSON.stringify(fullState).substring(0, 200));
        return { accepted: false, reason: "no_valid_data_parsed" };
      }
      if (hasCompetitionInfo || hasAthletes) {
        this._hasConfirmedFops = true;
      }
      this.databaseState = {
        ...fullState,
        lastUpdate: Date.now(),
        initialized: true,
        databaseChecksum: incomingChecksum || fullState?.databaseChecksum || null
      };
      this._reindexDatabaseAthletes();
      const knownFops = Object.keys(this.fopUpdates);
      if (knownFops.length > 0) {
        for (const fopName of knownFops) {
          this._incrementFopVersion(fopName);
        }
      } else {
        this._incrementFopVersion("A");
      }
      this.state = this.databaseState;
      this.broadcast({
        type: "competition_initialized",
        payload: this.state,
        timestamp: Date.now()
      });
      this.emit("competition_initialized", {
        payload: this.state,
        timestamp: Date.now()
      });
      logger.log(`[Hub] Full competition data loaded: ${this.databaseState.competition?.name || "unknown competition"}`);
      logger.log(`[Hub] Athletes loaded: ${this.databaseState.athletes?.length || 0}`);
      logger.log(`[Hub] TopN settings: mensTeamSize=${this.databaseState.competition?.mensTeamSize}, womensTeamSize=${this.databaseState.competition?.womensTeamSize}`);
      if (!hadDatabase) {
        logger.log(`[Hub] ✅ DATABASE INITIALIZED - Competition: ${this.databaseState.competition?.name || "unknown"}, ${this.databaseState.athletes?.length || 0} athletes`);
      } else {
        logger.log(`[Hub] ✅ DATABASE UPDATED - Competition: ${this.databaseState.competition?.name || "unknown"}, ${this.databaseState.athletes?.length || 0} athletes`);
      }
      this.isLoadingDatabase = false;
      this.lastDatabaseLoad = Date.now();
      this.databaseRequested = 0;
      this.lastDatabaseChecksum = this.databaseState.databaseChecksum;
      this._fulfillResource("database");
      this.emit("database:ready");
      this.emit("database:received", { cached: false });
      if (this.isReady()) {
        logger.log("[Hub] ✅ HUB READY - Database and translations loaded");
        this.emit("hub:ready");
        this.emit("hub_ready_broadcast", {
          message: "Hub ready - database and translations loaded",
          timestamp: Date.now()
        });
        this.broadcast({
          type: "hub_ready",
          message: "Hub ready - database and translations loaded",
          timestamp: Date.now()
        });
      }
      this.isLoadingDatabase = false;
      return { accepted: true };
    } catch (error) {
      logger.error("[Hub] Error processing full competition data:", error);
      this.isLoadingDatabase = false;
      return { accepted: false, reason: "processing_error", error: error.message };
    }
  }
  /**
   * Parse OWLCMS form parameters into browser-friendly format
   */
  parseOwlcmsUpdate(params) {
    const result = {};
    if (params.competitionName) {
      result.competition = {
        name: params.competitionName,
        fop: params.fop,
        state: params.fopState,
        currentSession: params.sessionName || "A"
      };
    }
    if (params.fullName) {
      result.currentAttempt = {
        athleteName: params.fullName,
        teamName: params.teamName,
        startNumber: params.startNumber ? parseInt(params.startNumber) : null,
        categoryName: params.categoryName,
        attempt: params.attempt,
        attemptNumber: params.attemptNumber ? parseInt(params.attemptNumber) : null,
        weight: params.weight ? parseInt(params.weight) : null,
        timeAllowed: params.timeAllowed ? parseInt(params.timeAllowed) : null
      };
    }
    const timerState = this.parseTimerState(params);
    if (timerState) {
      result.timer = timerState;
    }
    if (params.sessionAthletes && typeof params.sessionAthletes === "object") {
      result.athletes = params.sessionAthletes;
    }
    if (params.liftingOrderAthletes && typeof params.liftingOrderAthletes === "object") {
      result.liftingOrder = params.liftingOrderAthletes;
    }
    result.leaders = params.leaders && typeof params.leaders === "object" ? params.leaders : [];
    if (params.break === "true") {
      result.isBreak = true;
      result.breakType = params.breakType;
      result.ceremonyType = params.ceremonyType;
    } else {
      result.isBreak = false;
      result.breakType = null;
      result.ceremonyType = null;
    }
    result.displaySettings = {
      showLiftRanks: params.showLiftRanks === "true",
      showTotalRank: params.showTotalRank === "true",
      showSinclair: params.showSinclair === "true",
      showSinclairRank: params.showSinclairRank === "true",
      wideTeamNames: params.wideTeamNames === "true",
      sinclairMeet: params.sinclairMeet === "true",
      mode: params.mode
    };
    if (params.sessionName) {
      result.sessionInfo = {
        name: params.sessionName,
        description: params.sessionDescription,
        info: params.sessionInfo,
        liftsDone: params.liftsDone
      };
    }
    if (params.recordKind && params.recordKind !== "none") {
      result.records = {
        kind: params.recordKind,
        message: params.recordMessage,
        records: params.records
      };
    }
    return result;
  }
  /**
   * Parse timer state from OWLCMS parameters
   */
  parseTimerState(params) {
    if (params.timeAllowed && params.timeRemaining !== void 0) {
      const duration = parseInt(params.timeAllowed);
      const legacy = deriveLegacyAthleteWarningThresholds(duration);
      return {
        state: params.timeRemaining > 0 ? "running" : "stopped",
        timeAllowed: duration,
        timeRemaining: parseInt(params.timeRemaining || 0),
        initialWarningMillis: parseOptionalMillis(params.athleteInitialWarningMillis) ?? legacy.athleteInitialWarningMillis,
        finalWarningMillis: parseOptionalMillis(params.athleteFinalWarningMillis) ?? legacy.athleteFinalWarningMillis,
        indefinite: params.indefinite === "true"
      };
    }
    return {
      state: "stopped",
      timeAllowed: 6e4,
      timeRemaining: 0,
      initialWarningMillis: -1,
      finalWarningMillis: 3e4,
      indefinite: false
    };
  }
  _applyAthleteWarningFallbacks(state) {
    if (!state) {
      return;
    }
    const explicitInitial = parseOptionalMillis(state.athleteInitialWarningMillis);
    const explicitFinal = parseOptionalMillis(state.athleteFinalWarningMillis);
    let duration = parseOptionalMillis(state.timeAllowed);
    if (duration === null && (state.athleteTimerEventType === "SetTime" || state.athleteTimerEventType === "StartTime")) {
      duration = parseOptionalMillis(state.athleteMillisRemaining);
    }
    const legacy = deriveLegacyAthleteWarningThresholds(duration);
    state.athleteInitialWarningMillis = explicitInitial ?? legacy.athleteInitialWarningMillis;
    state.athleteFinalWarningMillis = explicitFinal ?? legacy.athleteFinalWarningMillis;
  }
  /**
   * Handle config upload from OWLCMS
   */
  handleConfig(configData) {
    logger.log("[Hub] Received config from OWLCMS");
    this.hasConfig = true;
    if (!this.state) {
      this.state = {
        competition: { name: "Loading...", fop: "A", state: "INACTIVE" },
        athletes: [],
        liftingOrder: [],
        currentAttempt: null,
        timer: { state: "stopped", timeAllowed: 6e4, timeRemaining: 0 },
        lastUpdate: Date.now()
      };
    }
    return { accepted: true };
  }
  /**
   * Subscribe to state changes (for SSE clients)
   */
  subscribe(callback) {
    this.subscribers.add(callback);
    this.metrics.activeClients++;
    if (this.state) {
      callback({
        type: "init",
        payload: this.state,
        timestamp: Date.now()
      });
    } else {
      callback({
        type: "waiting",
        message: "Waiting for competition data from OWLCMS...",
        timestamp: Date.now()
      });
    }
    return () => {
      this.subscribers.delete(callback);
      this.metrics.activeClients--;
    };
  }
  /**
   * Broadcast message to all subscribers (with selective debouncing per FOP and event type)
   */
  broadcast(message) {
    const { fopName, eventType, debounceKey } = buildBroadcastDebounceKey(message);
    const now = Date.now();
    if (shouldDebounceBroadcast(message)) {
      const lastBroadcast = this.lastBroadcastTime[debounceKey] || 0;
      const timeSinceLastBroadcast = now - lastBroadcast;
      if (timeSinceLastBroadcast < this.broadcastDebounceMs) {
        logger.debug(`[Hub] Debouncing ${eventType} for ${fopName} (${timeSinceLastBroadcast}ms since last)`);
        return;
      }
      this.lastBroadcastTime[debounceKey] = now;
    }
    this.metrics.messagesBroadcast++;
    for (const callback of this.subscribers) {
      try {
        callback(message);
      } catch (error) {
        logger.error("[Hub] Error broadcasting to subscriber:", error);
        this.subscribers.delete(callback);
        this.metrics.activeClients--;
      }
    }
  }
  /**
   * Get hub metrics
   */
  getMetrics() {
    return { ...this.metrics };
  }
  /**
   * Get current state (legacy - returns combined state)
   */
  getState() {
    return this.state;
  }
  /**
   * Check if hub is fully ready for basic operations
   * Returns true when database and translations are loaded
   * This is the minimum required state for scoreboards to function
   */
  isReady() {
    const hasDatabase = !!(this.databaseState && (this.databaseState.competition || Array.isArray(this.databaseState.athletes)));
    const hasTranslations = this.translationsReady;
    return hasDatabase && hasTranslations;
  }
  /**
   * Get the full database state (raw athlete data)
   */
  getDatabaseState() {
    return this.databaseState;
  }
  /**
   * Get current local assets URL prefix (default: '/local').
   */
  getLocalUrlPrefix() {
    return this._localUrlPrefix;
  }
  /**
   * Configure the local assets URL prefix.
   */
  setLocalUrlPrefix({ prefix = "/local" } = {}) {
    this._localUrlPrefix = prefix;
  }
  /**
   * Optional directory where OWLCMS-delivered ZIP resources are written.
   */
  getLocalFilesDir() {
    return this._localFilesDir;
  }
  setLocalFilesDir({ localFilesDir = null } = {}) {
    this._localFilesDir = localFilesDir;
  }
  /**
   * Check which preconditions are missing
   * @returns {string[]} Array of missing precondition names: 'database', 'translations', 'flags', 'pictures'
   * 
   * Precondition Details:
   * - 'database': Full competition data (athletes, categories, FOPs) via type="database" message
   * - 'translations': All 26 locale translation maps (~1MB uncompressed, 400KB gzipped)
   *   * Format: type="translations" with payload { "en": {...}, "fr": {...}, ... }
   *   * OWLCMS can send as JSON text message OR as binary frame with ZIP payload
   *   * If using ZIP: Send as binary frame with [type_length:4] ["translations_zip"] [ZIP buffer]
   *   * ZIP should contain single file "translations.json" with all 26 locales
   * - 'flags_zip': Country/team flag images as binary ZIP frames (optional, per-plugin)
   * - 'logos_zip': Team/federation logos as binary ZIP frames (optional, per-plugin)
   * - 'pictures_zip': Athlete/team pictures as binary ZIP frames (optional, per-plugin)
   * 
   * Base preconditions (database, translations) are always checked.
   * Optional preconditions (flags, logos, pictures) are only requested when a plugin needs them.
   */
  getMissingPreconditions() {
    const missing = [];
    if (!this.databaseState || !this.databaseState.athletes || this.databaseState.athletes.length === 0) {
      missing.push("database");
    }
    if (!this.translationsReady) {
      missing.push("translations_zip");
      logger.log(`[Hub] 🔄 Queueing translations_zip precondition`);
    }
    if (missing.length > 0) {
      this._trackPendingResources(missing);
    }
    return missing;
  }
  /**
   * Check if specific plugin preconditions are met
   * Called by plugin helpers to verify their required resources are loaded
   * @param {Array<string>} requires - Array of required resource types (e.g., ['flags_zip', 'logos_zip'])
   * @returns {Array<string>} Array of missing resource types
   */
  checkPluginPreconditions(requires = []) {
    const missing = [];
    for (const resource of requires) {
      switch (resource) {
        case "flags_zip":
          if (!this.flagsLoaded) missing.push("flags_zip");
          break;
        case "logos_zip":
          if (!this.logosLoaded) missing.push("logos_zip");
          break;
        case "pictures_zip":
          if (!this.picturesLoaded) missing.push("pictures_zip");
          break;
        case "gamx_zip":
          if (!this.gamxLoaded) missing.push("gamx_zip");
          break;
      }
    }
    return missing;
  }
  /**
   * Request missing plugin preconditions from OWLCMS and wait for them to load
   * Sends a JSON message over WebSocket to trigger resource download
   * Returns a Promise that resolves when all requested resources are loaded (or timeout)
   * @param {Array<string>} missing - Array of missing resource types to request
   * @param {number} timeoutMs - Timeout in milliseconds (default: 30000)
   * @returns {Promise<boolean>} true if all resources loaded, false on timeout
   */
  async requestPluginPreconditions(missing = [], timeoutMs = 3e4) {
    if (missing.length === 0) return true;
    logger.log(`[Hub] 📦 Plugin requesting resources: ${missing.join(", ")}`);
    if (!this._requestResourcesCallback) {
      logger.error("[Hub] Cannot request resources - callback not set");
      return false;
    }
    const resourceToEvent = {
      "flags_zip": "flags_loaded",
      "logos_zip": "logos_loaded",
      "pictures_zip": "pictures_loaded",
      "gamx_zip": "gamx_loaded"
    };
    const pendingEvents = missing.map((r) => resourceToEvent[r]).filter((e) => e);
    if (pendingEvents.length === 0) {
      return this.requestResources(missing);
    }
    const remaining = new Set(pendingEvents);
    const listeners = /* @__PURE__ */ new Map();
    let resolved = false;
    const cleanup = () => {
      for (const [eventName, listener] of listeners) {
        this.removeListener(eventName, listener);
      }
      listeners.clear();
    };
    const loadPromise = new Promise((resolve) => {
      const checkComplete = (eventName) => {
        if (resolved) return;
        remaining.delete(eventName);
        logger.debug(`[Hub] Resource loaded: ${eventName}, remaining: ${[...remaining].join(", ") || "none"}`);
        if (remaining.size === 0) {
          resolved = true;
          cleanup();
          resolve(true);
        }
      };
      pendingEvents.forEach((eventName) => {
        const listener = () => checkComplete(eventName);
        listeners.set(eventName, listener);
        this.on(eventName, listener);
      });
      const stillMissing = this.checkPluginPreconditions(missing);
      if (stillMissing.length === 0) {
        logger.info("[Hub] Resources loaded while setting up listeners - resolving immediately");
        resolved = true;
        cleanup();
        resolve(true);
        return;
      }
    });
    this.requestResources(missing);
    const timeoutPromise = new Promise((resolve) => {
      setTimeout(() => {
        if (!resolved) {
          logger.warn(`[Hub] Timeout waiting for resources after ${timeoutMs}ms`);
          resolved = true;
          cleanup();
        }
        resolve(false);
      }, timeoutMs);
    });
    return Promise.race([loadPromise, timeoutPromise]);
  }
  /**
   * Ensure plugin preconditions are met (blocking)
   * Checks if resources are loaded, requests them if missing, and waits for them to arrive.
   * Plugins can simply await this call and proceed - no need for manual event handling.
   * 
   * @param {Array<string>} requires - Array of required resource types (e.g., ['logos_zip', 'flags_zip'])
   * @param {number} timeoutMs - Timeout in milliseconds (default: 30000)
   * @returns {Promise<boolean>} true if all resources are available, false on timeout
   * 
   * @example
   * // In a plugin helper:
   * const ready = await competitionHub.ensurePluginPreconditions(['logos_zip']);
   * if (!ready) return { status: 'waiting', message: 'Resources timeout' };
   * // proceed with data processing - logos are guaranteed to be loaded
   */
  async ensurePluginPreconditions(requires = [], timeoutMs = 3e4) {
    if (requires.length === 0) return true;
    const missing = this.checkPluginPreconditions(requires);
    if (missing.length === 0) {
      return true;
    }
    logger.info(`[Hub] Ensuring preconditions: ${requires.join(", ")} (missing: ${missing.join(", ")})`);
    return this.requestPluginPreconditions(missing, timeoutMs);
  }
  /**
   * Ask OWLCMS for fresh copies of resources and wait for them to arrive.
   *
   * Sends a single 428 with refresh:true, so OWLCMS rebuilds its cached archives
   * before answering; the database is always exported from current state.
   * Waits for the database and translations, which OWLCMS always sends. Archives
   * (flags, logos, pictures, GAMX) are waited for only when already loaded: OWLCMS
   * does not send empty archives, so waiting for one never received would always
   * time out. They are still requested.
   *
   * @param {Array<string>} resources - e.g. ['database', 'logos_zip', 'flags_zip']
   * @param {object} [options]
   * @param {number} [options.timeoutMs=10000] - Maximum time to wait
   * @returns {Promise<{sent: boolean, received: string[], timedOut: string[]}>}
   */
  async refreshResources(resources = ["database"], { timeoutMs = 1e4 } = {}) {
    const requested = [...new Set(resources.filter((r) => REFRESH_EVENTS[r]))];
    if (requested.length === 0) {
      return { sent: false, received: [], timedOut: [] };
    }
    const awaited = requested.filter((r) => r === "database" || r === "translations_zip" || this._isResourceLoaded(r));
    const remaining = new Set(awaited);
    const received = [];
    const listeners = /* @__PURE__ */ new Map();
    let finish;
    const done = new Promise((resolve) => {
      finish = resolve;
    });
    for (const resource of awaited) {
      const listener = () => {
        if (!remaining.delete(resource)) return;
        received.push(resource);
        if (remaining.size === 0) finish();
      };
      listeners.set(resource, listener);
      this.on(REFRESH_EVENTS[resource], listener);
    }
    const startTime = Date.now();
    let sent = false;
    try {
      while (!sent && Date.now() - startTime < timeoutMs) {
        sent = typeof this._requestResourcesCallback === "function" && this._requestResourcesCallback(requested, {
          message: "Precondition Required: Fresh resources requested",
          reason: "resource_refresh",
          logLabel: "resource refresh",
          refresh: true
        });
        if (!sent) {
          await new Promise((r) => setTimeout(r, 500));
        }
      }
      if (sent && remaining.size > 0) {
        const waitMs = Math.max(0, timeoutMs - (Date.now() - startTime));
        let timer;
        await Promise.race([
          done,
          new Promise((resolve) => {
            timer = setTimeout(resolve, waitMs);
          })
        ]);
        clearTimeout(timer);
      }
    } finally {
      for (const [resource, listener] of listeners) {
        this.removeListener(REFRESH_EVENTS[resource], listener);
      }
    }
    const timedOut = [...remaining];
    if (!sent) {
      logger.warn(`[Hub] Resource refresh not sent (no OWLCMS connection): ${requested.join(", ")}`);
    } else if (timedOut.length > 0) {
      logger.warn(`[Hub] Resource refresh timed out after ${timeoutMs}ms waiting for: ${timedOut.join(", ")}`);
    } else {
      logger.info(`[Hub] Resource refresh complete: ${requested.join(", ")}`);
    }
    return { sent, received, timedOut };
  }
  /**
   * Refresh everything the tracker currently holds: database, translations and flags,
   * plus logos, pictures and GAMX tables when they have been loaded.
   * Keeps the OWLCMS connection open (unlike closeConnection()).
   *
   * @param {object} [options]
   * @param {number} [options.timeoutMs=10000] - Maximum time to wait
   * @returns {Promise<{sent: boolean, received: string[], timedOut: string[]}>}
   */
  async requestFullRefresh({ timeoutMs = 1e4 } = {}) {
    const resources = ["database", "translations_zip", "flags_zip"];
    if (this.logosLoaded) resources.push("logos_zip");
    if (this.picturesLoaded) resources.push("pictures_zip");
    if (this.gamxLoaded) resources.push("gamx_zip");
    return this.refreshResources(resources, { timeoutMs });
  }
  _isResourceLoaded(resource) {
    switch (resource) {
      case "database":
        return Boolean(this.databaseState?.athletes?.length);
      case "translations_zip":
        return Boolean(this.translationsReady);
      case "flags_zip":
        return Boolean(this.flagsLoaded);
      case "logos_zip":
        return Boolean(this.logosLoaded);
      case "pictures_zip":
        return Boolean(this.picturesLoaded);
      case "gamx_zip":
        return Boolean(this.gamxLoaded);
      default:
        return false;
    }
  }
  /**
   * Get the latest UPDATE message for a specific FOP
   * @param {Object} options - Options object
   * @param {string} options.fopName - Name of the FOP (e.g., 'A', 'B')
   * @returns {Object|null} Latest update data with precomputed liftingOrderAthletes, sessionAthletes, etc.
   */
  getFopUpdate({ fopName = "A" } = {}) {
    if (!this.isReady()) {
      return null;
    }
    const update = this.fopUpdates[fopName] || null;
    if (update && this.decisionBlocks[fopName]) {
      update.decisionBlock = snapshotDecisionBlock(this.decisionBlocks[fopName], Date.now());
    }
    return update;
  }
  _getOrCreateDecisionBlock(fopName) {
    if (!this.decisionBlocks[fopName]) {
      this.decisionBlocks[fopName] = createDecisionBlockState();
    }
    return this.decisionBlocks[fopName];
  }
  _resolveAthleteAgeGroups(athleteKey, mergedState = null) {
    const normalizedKey = this._normalizeAthleteKey(athleteKey);
    if (!normalizedKey) return "";
    const dbAthlete = this.databaseAthleteIndex?.get(normalizedKey) || null;
    const participations = dbAthlete?.participations;
    if (!Array.isArray(participations) || participations.length === 0) return "";
    const categories = this.databaseState?.categories;
    const codeToAgeGroup = /* @__PURE__ */ new Map();
    if (Array.isArray(categories)) {
      for (const cat of categories) {
        if (cat?.code && cat?.ageGroupCode) {
          codeToAgeGroup.set(cat.code, cat.ageGroupCode);
        }
      }
    }
    const seen = /* @__PURE__ */ new Set();
    const codes = [];
    for (const participation of participations) {
      const catCode = participation?.categoryCode;
      if (!catCode) continue;
      const agCode = codeToAgeGroup.get(catCode) || "";
      if (agCode && !seen.has(agCode)) {
        seen.add(agCode);
        codes.push(agCode);
      }
    }
    return codes.join(", ");
  }
  _resolveDecisionBlockAthlete(fopName, athleteKey, fallbackName, mergedState = {}) {
    const normalizedKey = this._normalizeAthleteKey(athleteKey);
    const sessionAthletes = Array.isArray(mergedState.startOrderAthletes) ? mergedState.startOrderAthletes : [];
    let matched = null;
    if (normalizedKey) {
      matched = sessionAthletes.find((a) => a && !a.isSpacer && this._normalizeAthleteKey(a.key ?? a.athleteKey) === normalizedKey) || this.databaseAthleteIndex?.get(normalizedKey) || null;
    }
    const currentKey = this._normalizeAthleteKey(mergedState.currentAthleteKey);
    const isCurrent = Boolean(normalizedKey && currentKey && normalizedKey === currentKey);
    const startNumber = matched?.startNumber ?? (isCurrent || !normalizedKey ? mergedState.startNumber : "") ?? "";
    const fullName = matched?.fullName || fallbackName || (isCurrent ? mergedState.fullName : "") || "";
    const ageGroups = this._resolveAthleteAgeGroups(normalizedKey, mergedState);
    if (!fullName && !startNumber && !normalizedKey) {
      return null;
    }
    return {
      key: athleteKey ?? null,
      startNumber: startNumber !== null && startNumber !== void 0 ? String(startNumber) : "",
      fullName,
      ageGroups
    };
  }
  /**
   * Get ordered session entries (start order) with spacer markers (V2 only).
   */
  getStartOrderEntries({ fopName = "A", includeSpacer = false, includeSpacers } = {}) {
    const update = this.getFopUpdate({ fopName });
    if (!update) return [];
    const entries = update.startOrderAthletes || [];
    if (!entries.length) return [];
    const include = includeSpacers ?? includeSpacer;
    if (include) {
      return entries;
    }
    return entries.filter((entry) => entry && !entry.isSpacer);
  }
  /**
   * Convenience helper returning session athletes (no spacers) from the normalized start order.
   * @returns {Array<Object>} Array of athlete payloads enriched with classname/athleteKey
   */
  getSessionAthletes({ fopName = "A", includeSpacer = false, includeSpacers } = {}) {
    const include = includeSpacers ?? includeSpacer;
    return this.getStartOrderEntries({ fopName, includeSpacer: include });
  }
  /**
   * Get ordered lifting queue entries with spacer markers (snatch vs clean & jerk split) using V2 data only.
   */
  getLiftingOrderEntries({ fopName = "A", includeSpacer = false, includeSpacers } = {}) {
    const update = this.getFopUpdate({ fopName });
    if (!update) return [];
    const entries = update.liftingOrderAthletes || [];
    if (!entries.length) return [];
    const include = includeSpacers ?? includeSpacer;
    if (include) {
      return entries;
    }
    return entries.filter((entry) => entry && !entry.isSpacer);
  }
  /**
   * Get all FOP updates
   * @returns {Object} Map of FOP name to latest update data
   */
  getAllFopUpdates() {
    return this.fopUpdates;
  }
  /**
   * Resolve team name from team ID using indexed teams from database
   * @param {number|string} teamId - Team ID
   * @returns {string|null} Team name or null if not found
   */
  getTeamNameById({ teamId } = {}) {
    return this._getTeamNameById(teamId);
  }
  /**
   * Get all timetable entries mapping sessions to official roles and teams.
   * @returns {Array} List of timetable entries with { sessionName, roleCategory, teamNumber }
   */
  getTimetable() {
    return this.databaseState?.technicalOfficialsTimetable || [];
  }
  /**
   * Get all technical officials (referees, jury, marshals, etc.) from the database payload.
   * @returns {Array} List of officials as provided by OWLCMS
   */
  getTechnicalOfficials() {
    return this.databaseState?.technicalOfficials || [];
  }
  /**
   * Get timetable entries for a specific session.
   * @param {string} sessionName - Name of the session/group
   * @returns {Array} Timetable entries for this session
   */
  getTimetableForSession({ sessionName } = {}) {
    if (!sessionName) {
      return [];
    }
    const allEntries = this.getTimetable();
    return allEntries.filter((entry) => entry.sessionName === sessionName);
  }
  /**
   * Get team assignment for a specific session and role.
   * @param {string} sessionName - Name of the session/group
   * @param {string} roleCategory - Official role (REFEREE, JURY_MEMBER, etc.)
   * @returns {number|null} Team number assigned to this role in this session
   */
  getTeamForSessionRole({ sessionName, roleCategory } = {}) {
    if (!sessionName || !roleCategory) {
      return null;
    }
    const entries = this.getTimetableForSession({ sessionName });
    const entry = entries.find((e) => e.roleCategory === roleCategory);
    return entry ? entry.teamNumber : null;
  }
  /**
   * Get all officials assigned to a specific team (across all sessions).
   * @param {number} teamNumber - Team number to look up
   * @returns {Array} List of { sessionName, roleCategory, teamNumber }
   */
  getTeamOfficials({ teamNumber } = {}) {
    if (teamNumber === null || teamNumber === void 0) {
      return [];
    }
    const allEntries = this.getTimetable();
    return allEntries.filter((entry) => entry.teamNumber === teamNumber);
  }
  /**
   * Monotonic per-FOP version counter for plugin cache invalidation.
   */
  getFopStateVersion({ fopName = "A" } = {}) {
    return this._fopVersions[fopName] || 0;
  }
  _incrementFopVersion(fopName) {
    this._fopVersions[fopName] = (this._fopVersions[fopName] || 0) + 1;
  }
  /**
   * Invalidate every cache keyed by FOP: the API response cache (getFopStateVersion) and the plugin caches
   * (buildCacheKey, which uses each FOP's lastDataUpdate). For changes that affect all pages without a FOP update.
   */
  _invalidateAllFopCaches() {
    const now = Date.now();
    const knownFops = Object.keys(this.fopUpdates);
    for (const fopName of knownFops.length > 0 ? knownFops : ["A"]) {
      this._incrementFopVersion(fopName);
      const fopUpdate = this.fopUpdates[fopName];
      if (fopUpdate) {
        fopUpdate.lastDataUpdate = Math.max(now, (fopUpdate.lastDataUpdate || 0) + 1);
      }
    }
  }
  /**
   * Update session status tracking based on incoming message
   * Detects when a session is done (GroupDone event) and when it's reopened
   * 
   * A session returns to "in progress" (not done) when ANY of the following is received:
   * - Timer event (athleteTimerEventType)
   * - Decision event (decisionEventType)
   * - Any other update event (uiEvent that is not GroupDone)
   * 
   * @param {string} fopName - Name of the FOP
   * @param {Object} params - Message parameters
   */
  updateSessionStatus(fopName, params) {
    const uiEvent = params.uiEvent;
    const sessionName = params.sessionName || "";
    const breakType = params.breakType || "";
    if (!this.fopSessionStatus[fopName]) {
      this.fopSessionStatus[fopName] = {
        isDone: false,
        sessionName: "",
        lastActivity: Date.now()
      };
    }
    const status = this.fopSessionStatus[fopName];
    const wasSessionDone = status.isDone;
    if (uiEvent === "GroupDone" || breakType === "GROUP_DONE") {
      status.isDone = true;
      status.sessionName = sessionName;
      status.lastActivity = Date.now();
      if (!wasSessionDone) {
        logger.log(`[Hub] 🏁 Session completed for FOP ${fopName} (session: ${sessionName || "none"})`);
      }
    } else if (status.isDone && (uiEvent || params.athleteTimerEventType || params.decisionEventType)) {
      const previousSessionName = status.sessionName;
      status.isDone = false;
      status.sessionName = sessionName;
      status.lastActivity = Date.now();
      logger.log(`[Hub] 🔄 Session reopened for FOP ${fopName} (was: ${previousSessionName}, now: ${sessionName || "active"})`);
    } else if (!status.isDone) {
      status.sessionName = sessionName;
      status.lastActivity = Date.now();
    }
  }
  /**
   * Get session status for a specific FOP
   * @param {Object} options - Options object
   * @param {string} options.fopName - Name of the FOP
   * @returns {Object} Session status { isDone, sessionName, lastActivity }
   */
  getSessionStatus({ fopName = "A" } = {}) {
    return this.fopSessionStatus[fopName] || {
      isDone: false,
      sessionName: "",
      lastActivity: 0
    };
  }
  /**
   * Check if a session is done for a specific FOP
   * @param {Object} options - Options object
   * @param {string} options.fopName - Name of the FOP
   * @returns {boolean} True if session is complete
   */
  isSessionDone({ fopName = "A" } = {}) {
    const status = this.fopSessionStatus[fopName];
    return status ? status.isDone : false;
  }
  /**
   * Get list of available FOP names (extracted from database or FOP updates)
   * @returns {Array<string>} Array of FOP names (e.g., ['Platform_A', 'Platform_B'])
   */
  getAvailableFOPs() {
    if (this.databaseState?.fops && Array.isArray(this.databaseState.fops)) {
      return this.databaseState.fops.map((fop) => fop.name || fop);
    }
    const fopsFromUpdates = Object.keys(this.fopUpdates);
    if (fopsFromUpdates.length > 0) {
      return fopsFromUpdates;
    }
    return ["A"];
  }
  hasConfirmedFops() {
    return this._hasConfirmedFops;
  }
  /**
   * Get current athlete from FOP update
   * @param {string} fopName - Name of the FOP (default 'A')
   * @returns {Object|null} Current athlete with weight and attempt info, or null if not available
   */
  getCurrentAthlete({ fopName = "A" } = {}) {
    const update = this.getFopUpdate({ fopName });
    if (!update) return null;
    if (!update.currentAthleteKey) {
      return null;
    }
    const athlete = this._resolveAthleteByKey(update, update.currentAthleteKey);
    if (!athlete) {
      return null;
    }
    return this._enrichAthleteData(athlete, update);
  }
  /**
   * Get next athlete from FOP update
   * @param {string} fopName - Name of the FOP (default 'A')
   * @returns {Object|null} Next athlete with weight and attempt info, or null if not available
   */
  getNextAthlete({ fopName = "A" } = {}) {
    const update = this.getFopUpdate({ fopName });
    if (!update) return null;
    const nextKey = update.nextAthleteKey || this._findNeighborKeyInOrder(update, 1);
    if (!nextKey) {
      return null;
    }
    const athlete = this._resolveAthleteByKey(update, nextKey);
    if (!athlete) {
      return null;
    }
    return this._enrichAthleteData(athlete, update);
  }
  /**
   * Get previous athlete from FOP update
   * @param {string} fopName - Name of the FOP (default 'A')
   * @returns {Object|null} Previous athlete with weight and attempt info, or null if not available
   */
  getPreviousAthlete({ fopName = "A" } = {}) {
    const update = this.getFopUpdate({ fopName });
    if (!update) return null;
    const prevKey = update.previousAthleteKey || this._findNeighborKeyInOrder(update, -1);
    if (!prevKey) {
      return null;
    }
    const athlete = this._resolveAthleteByKey(update, prevKey);
    if (!athlete) {
      return null;
    }
    return this._enrichAthleteData(athlete, update);
  }
  /**
   * Enrich athlete data with current weight and attempt information
   * @private
   * @param {Object} athlete - Raw athlete object
   * @param {Object} update - FOP update object for context
   * @returns {Object} Enriched athlete object with currentWeight, currentAttempt, currentLiftType
   */
  _enrichAthleteData(athlete, update) {
    if (!athlete) return null;
    let baseAthlete = athlete;
    let displayInfo = null;
    if (athlete.athlete && typeof athlete.athlete === "object") {
      baseAthlete = athlete.athlete;
      displayInfo = athlete.displayInfo || null;
    } else {
      baseAthlete = { ...athlete };
    }
    const enriched = { ...baseAthlete };
    if (displayInfo && typeof displayInfo === "object") {
      Object.assign(enriched, displayInfo);
    }
    const attemptsDone = baseAthlete.attemptsDone || 0;
    const currentLiftType = attemptsDone < 3 ? "snatch" : "cleanJerk";
    const currentAttemptNum = attemptsDone % 3 + 1;
    let currentWeight = null;
    if (currentLiftType === "snatch") {
      const fieldPrefix = "snatch" + currentAttemptNum;
      currentWeight = this._extractWeight(baseAthlete, fieldPrefix);
    } else {
      const fieldPrefix = "cleanJerk" + currentAttemptNum;
      currentWeight = this._extractWeight(baseAthlete, fieldPrefix);
    }
    enriched.currentWeight = currentWeight;
    enriched.currentAttempt = currentAttemptNum;
    enriched.currentLiftType = currentLiftType;
    enriched.attemptsDone = attemptsDone;
    return enriched;
  }
  /**
   * Extract weight for a specific attempt (V2 format)
   * Priority: change2 > change1 > declaration > automaticProgression
   * @private
   * @param {Object} athlete - Athlete object
   * @param {string} fieldPrefix - Field prefix (e.g., 'snatch1', 'cleanJerk2')
   * @returns {number|null} Weight in kg, or null if not found
   */
  _extractWeight(athlete, fieldPrefix) {
    const change2 = this._parseNumeric(athlete[fieldPrefix + "Change2"]);
    if (change2 !== null) {
      return change2;
    }
    const change1 = this._parseNumeric(athlete[fieldPrefix + "Change1"]);
    if (change1 !== null) {
      return change1;
    }
    const declaration = this._parseNumeric(athlete[fieldPrefix + "Declaration"]);
    if (declaration !== null) {
      return declaration;
    }
    const automatic = this._parseNumeric(athlete[fieldPrefix + "AutomaticProgression"]);
    if (automatic !== null) {
      return automatic;
    }
    return null;
  }
  _extractWeightForContext(athlete, attemptContext) {
    if (!attemptContext || !attemptContext.hasRemainingAttempt) {
      return null;
    }
    const prefix = attemptContext.currentLiftType === "snatch" ? "snatch" : "cleanJerk";
    const attemptNumber = Math.min(Math.max(attemptContext.attemptNumber, 1), 3);
    return this._extractWeight(athlete, `${prefix}${attemptNumber}`);
  }
  _determineAttemptContext(athlete) {
    const snatchAttempts = this._countActualLifts([
      athlete.snatch1ActualLift,
      athlete.snatch2ActualLift,
      athlete.snatch3ActualLift
    ]);
    const cleanJerkAttempts = this._countActualLifts([
      athlete.cleanJerk1ActualLift,
      athlete.cleanJerk2ActualLift,
      athlete.cleanJerk3ActualLift
    ]);
    const totalAttemptsDone = snatchAttempts + cleanJerkAttempts;
    const hasRemainingAttempt = totalAttemptsDone < 6;
    const inSnatch = totalAttemptsDone < 3;
    let attemptNumber = inSnatch ? snatchAttempts + 1 : cleanJerkAttempts + 1;
    attemptNumber = Math.max(1, Math.min(attemptNumber, 3));
    return {
      snatchAttempts,
      cleanJerkAttempts,
      totalAttemptsDone,
      hasRemainingAttempt,
      currentLiftType: inSnatch ? "snatch" : "cleanJerk",
      attemptNumber
    };
  }
  _countActualLifts(values = []) {
    return values.reduce((count, value) => value !== null && value !== void 0 ? count + 1 : count, 0);
  }
  _parseNumeric(value) {
    if (value === null || value === void 0 || value === "") {
      return null;
    }
    if (typeof value === "number") {
      return Number.isNaN(value) ? null : value;
    }
    if (typeof value === "string") {
      const trimmed = value.trim();
      if (!trimmed) return null;
      const parsed = Number(trimmed);
      return Number.isNaN(parsed) ? null : parsed;
    }
    return null;
  }
  _sanitizeInboundPayload(params) {
    if (!params || typeof params !== "object") {
      return params;
    }
    const sanitized = { ...params };
    if (sanitized.decisionEventType === "initialDecision") {
      sanitized.decisionEventType = "INITIAL_DECISION";
    }
    const jsonFields = [
      "sessionAthletes",
      "startOrderKeys",
      "liftingOrderKeys",
      "startOrderAthletes",
      "liftingOrderAthletes",
      "leaders",
      "records",
      "decisionState",
      "adjudicationDecision"
    ];
    for (const field of jsonFields) {
      if (field in sanitized) {
        sanitized[field] = this._parseMaybeJson(sanitized[field]);
      }
    }
    Array.isArray(sanitized.startOrderAthletes) ? sanitized.startOrderAthletes : Array.isArray(sanitized.startOrderKeys) ? sanitized.startOrderKeys : null;
    const liftingOrderSource = Array.isArray(sanitized.liftingOrderAthletes) ? sanitized.liftingOrderAthletes : Array.isArray(sanitized.liftingOrderKeys) ? sanitized.liftingOrderKeys : null;
    if (Array.isArray(sanitized.startOrderKeys)) {
      const normalized = [];
      for (const e of sanitized.startOrderKeys) {
        if (!e) continue;
        if (typeof e === "string" || typeof e === "number") {
          normalized.push({ athleteKey: e });
        } else if (e.isSpacer || e.type === "spacer") {
          normalized.push({ isSpacer: true });
        } else if (e.athleteKey || e.key) {
          normalized.push({ athleteKey: e.athleteKey || e.key, classname: e.classname || e.className });
        } else {
          normalized.push(e);
        }
      }
      if (!sanitized.startOrderAthletes) {
        sanitized.startOrderAthletes = normalized;
      }
    }
    if (Array.isArray(sanitized.liftingOrderKeys)) {
      const normalized = [];
      for (const e of sanitized.liftingOrderKeys) {
        if (!e) continue;
        if (typeof e === "string" || typeof e === "number") {
          normalized.push({ athleteKey: e });
        } else if (e.isSpacer || e.type === "spacer") {
          normalized.push({ isSpacer: true });
        } else if (e.athleteKey || e.key) {
          normalized.push({ athleteKey: e.athleteKey || e.key, classname: e.classname || e.className });
        } else {
          normalized.push(e);
        }
      }
      if (!sanitized.liftingOrderAthletes) {
        sanitized.liftingOrderAthletes = normalized;
      }
    }
    if (liftingOrderSource) {
      sanitized.liftingOrderAthletes = liftingOrderSource;
      if (!sanitized.liftingOrderAthletesV2) {
        sanitized.liftingOrderAthletesV2 = liftingOrderSource;
      }
    }
    return sanitized;
  }
  _parseMaybeJson(value) {
    if (value === null || value === void 0) {
      return value;
    }
    if (typeof value === "string") {
      const trimmed = value.trim();
      if (!trimmed) {
        return value;
      }
      try {
        return JSON.parse(trimmed);
      } catch (error) {
        logger.warn("[Hub] Failed to parse JSON field from OWLCMS payload:", error.message);
        return value;
      }
    }
    return value;
  }
  _rebuildDerivedState(fopName) {
    const update = this.fopUpdates[fopName];
    if (!update) {
      return;
    }
    if (typeof update.leaders === "string") {
      update.leaders = this._parseMaybeJson(update.leaders);
    }
    const currentAthleteKey = this._normalizeAthleteKey(update.currentAthleteKey);
    const { athletesByKey, athletesArray } = this._flattenSessionAthletes(update.sessionAthletes, currentAthleteKey);
    update._sessionAthletesByKey = athletesByKey;
    update._sessionAthletesFlat = athletesArray;
    const startOrderKeys = update.startOrderKeys || update.startOrderAthletes || null;
    const liftingOrderKeys = update.liftingOrderKeys || update.liftingOrderAthletes || null;
    update._startOrder = this._buildOrderKeys(startOrderKeys);
    update._liftingOrder = this._buildOrderKeys(liftingOrderKeys);
    update.startOrderAthletes = this._resolveOrderToAthletes(update._startOrder, athletesByKey);
    update.liftingOrderAthletes = this._resolveOrderToAthletes(update._liftingOrder, athletesByKey);
  }
  /**
   * Flatten sessionAthletes array - unwrap V2 { athlete, displayInfo } format
   * and compute fullName if missing.
   * @returns {{ athletesByKey: Object, athletesArray: Array }}
   */
  _flattenSessionAthletes(sessionAthletes, currentAthleteKey = null) {
    const athletesByKey = /* @__PURE__ */ Object.create(null);
    const athletesArray = [];
    if (!Array.isArray(sessionAthletes) || sessionAthletes.length === 0) {
      return { athletesByKey, athletesArray };
    }
    for (const entry of sessionAthletes) {
      if (!entry) continue;
      let flat;
      if (entry.athlete && typeof entry.athlete === "object") {
        const rawAthlete = entry.athlete;
        const participations = Array.isArray(rawAthlete.participations) ? rawAthlete.participations : [];
        const mainParticipation = participations.find((p) => rawAthlete.categoryCode && p?.categoryCode === rawAthlete.categoryCode) || participations[0] || null;
        flat = {
          ...rawAthlete,
          rawSnatchRank: mainParticipation?.snatchRank ?? rawAthlete.snatchRank ?? null,
          rawCleanJerkRank: mainParticipation?.cleanJerkRank ?? rawAthlete.cleanJerkRank ?? null,
          rawTotalRank: mainParticipation?.totalRank ?? rawAthlete.totalRank ?? null,
          rawMedalRank: mainParticipation?.categoryScoreRank ?? mainParticipation?.totalRank ?? rawAthlete.totalRank ?? null,
          rawBestAthleteRank: mainParticipation?.bestAthleteRank ?? rawAthlete.sinclairRank ?? null,
          rawTotal: rawAthlete.total,
          rawBestSnatch: rawAthlete.bestSnatch
        };
        if (entry.displayInfo && typeof entry.displayInfo === "object") {
          Object.assign(flat, entry.displayInfo);
        }
      } else {
        flat = { ...entry };
      }
      if (!flat.fullName && (flat.firstName || flat.lastName)) {
        const lastName = (flat.lastName || "").toUpperCase();
        const firstName = flat.firstName || "";
        flat.fullName = lastName && firstName ? `${lastName}, ${firstName}` : lastName || firstName;
      }
      if (!flat.teamName && flat.team) {
        flat.teamName = this._getTeamNameById(flat.team);
      }
      if (!flat.category && flat.categoryCode) {
        flat.category = flat.categoryCode;
      }
      if (!flat.yearOfBirth && flat.fullBirthDate) {
        const year = isoYear(flat.fullBirthDate);
        if (year) {
          flat.yearOfBirth = year;
        }
      }
      if (Array.isArray(flat.sattempts)) {
        flat.sattempts = flat.sattempts.map((v) => this._normalizeAttemptValue(v));
      }
      if (Array.isArray(flat.cattempts)) {
        flat.cattempts = flat.cattempts.map((v) => this._normalizeAttemptValue(v));
      }
      if ((flat.bestSnatch === void 0 || flat.bestSnatch === "-") && Array.isArray(flat.sattempts)) {
        flat.bestSnatch = this._computeBestLift(flat.sattempts);
      }
      if ((flat.bestCleanJerk === void 0 || flat.bestCleanJerk === "-") && Array.isArray(flat.cattempts)) {
        flat.bestCleanJerk = this._computeBestLift(flat.cattempts);
      }
      const key = this._normalizeAthleteKey(flat.key ?? flat.id ?? flat.athleteKey);
      if (!key) continue;
      if (flat.classname === void 0 && currentAthleteKey && key === currentAthleteKey) {
        flat.classname = "current";
      }
      flat.athleteKey = key;
      athletesByKey[key] = flat;
      athletesArray.push(flat);
    }
    return { athletesByKey, athletesArray };
  }
  /**
   * Normalize an attempt value to standard format { stringValue, liftStatus }
   * 
   * OWLCMS V2 format sends objects: { value: 85, status: "good"|"bad"|"request"|"current"|"next"|null }
   * Legacy format sends numbers: positive = good lift, negative = failed, 0 or null = not attempted
   * 
   * Output liftStatus values (can be used directly as CSS classes):
   * - 'good' - successful lift (green)
   * - 'bad' - failed lift (red)
   * - 'current' - pending attempt for current athlete (should blink)
   * - 'next' - pending attempt for next athlete (highlighted)
   * - 'request' - pending attempt (not current or next athlete)
   * - 'empty' - no data
   */
  _normalizeAttemptValue(v) {
    if (v === null || v === void 0) {
      return { stringValue: "-", liftStatus: "empty" };
    }
    if (typeof v === "object" && "value" in v) {
      if (v.value === null || v.value === void 0) {
        return { stringValue: "-", liftStatus: "empty" };
      }
      const status = v.status || "request";
      return {
        stringValue: String(v.value),
        liftStatus: status
        // Directly use OWLCMS status: good, bad, request, current, next
      };
    }
    if (typeof v === "object" && v.stringValue !== void 0 && v.liftStatus !== void 0) {
      return v;
    }
    if (typeof v === "number") {
      if (v === 0) return { stringValue: "-", liftStatus: "empty" };
      if (v > 0) return { stringValue: String(v), liftStatus: "good" };
      return { stringValue: String(Math.abs(v)), liftStatus: "bad" };
    }
    const str = String(v).trim();
    if (str === "" || str === "-") return { stringValue: "-", liftStatus: "empty" };
    const n = parseFloat(str.replace(/[()]/g, ""));
    if (!Number.isNaN(n)) {
      const isFail = str.includes("(") || n < 0;
      return { stringValue: String(Math.abs(n)), liftStatus: isFail ? "bad" : "good" };
    }
    return { stringValue: str, liftStatus: "empty" };
  }
  /**
   * Compute best lift from normalized attempts array
   */
  _computeBestLift(attempts) {
    if (!Array.isArray(attempts)) return null;
    let best = null;
    for (const a of attempts) {
      if (a && a.liftStatus === "good" && a.stringValue) {
        const val = parseFloat(a.stringValue);
        if (!Number.isNaN(val) && (best === null || val > best)) {
          best = val;
        }
      }
    }
    return best;
  }
  /**
   * Build order keys array - normalize entries to { athleteKey } or { isSpacer: true }
   * @returns {{ keys: Array, spacerIndices: Set }}
   */
  _buildOrderKeys(orderEntries) {
    if (!Array.isArray(orderEntries) || orderEntries.length === 0) {
      return { keys: [], spacerIndices: /* @__PURE__ */ new Set() };
    }
    const keys = [];
    const spacerIndices = /* @__PURE__ */ new Set();
    for (let i = 0; i < orderEntries.length; i++) {
      const entry = orderEntries[i];
      if (!entry) continue;
      if (entry.isSpacer || entry.type === "spacer") {
        keys.push({ isSpacer: true });
        spacerIndices.add(keys.length - 1);
      } else if (typeof entry === "string" || typeof entry === "number") {
        keys.push({ athleteKey: this._normalizeAthleteKey(entry) });
      } else if (entry.athleteKey || entry.key || entry.athlete?.key) {
        keys.push({ athleteKey: this._normalizeAthleteKey(entry.athleteKey ?? entry.key ?? entry.athlete?.key) });
      } else {
        continue;
      }
    }
    return { keys, spacerIndices };
  }
  /**
   * Resolve order keys to full athlete objects for backwards compatibility
   * @returns {Array} Array of { isSpacer: true } or flat athlete objects with classname
   */
  _resolveOrderToAthletes(order, athletesByKey) {
    if (!order?.keys?.length) {
      return [];
    }
    return order.keys.map((entry) => {
      if (entry.isSpacer) {
        return { isSpacer: true };
      }
      const athlete = athletesByKey[entry.athleteKey];
      if (!athlete) {
        return { athleteKey: entry.athleteKey, isSpacer: false };
      }
      return athlete;
    });
  }
  _buildSessionAthleteMap(sessionAthletes) {
    if (!Array.isArray(sessionAthletes) || sessionAthletes.length === 0) {
      return {};
    }
    const map = /* @__PURE__ */ Object.create(null);
    for (const athlete of sessionAthletes) {
      if (!athlete) continue;
      const rawKey = athlete.key ?? athlete.id ?? athlete.athlete?.key ?? athlete.athlete?.id ?? athlete.athleteKey;
      const key = this._normalizeAthleteKey(rawKey);
      if (key) {
        map[key] = athlete;
      }
    }
    return map;
  }
  _mergeSessionAthletesIntoDatabase(fopName) {
    const update = this.fopUpdates[fopName];
    const sessionAthletes = update?.sessionAthletes;
    if (!Array.isArray(sessionAthletes) || sessionAthletes.length === 0) {
      return;
    }
    this._ensureDatabaseContainers(update);
    let changed = false;
    for (const sessionAthlete of sessionAthletes) {
      if (!sessionAthlete || typeof sessionAthlete !== "object") {
        continue;
      }
      let athleteData = sessionAthlete;
      if (sessionAthlete.athlete && typeof sessionAthlete.athlete === "object") {
        athleteData = { ...sessionAthlete.displayInfo || {}, ...sessionAthlete.athlete };
      }
      const normalizedKey = this._normalizeAthleteKey(athleteData.key);
      if (!normalizedKey) {
        continue;
      }
      const existing = this.databaseAthleteIndex.get(normalizedKey);
      if (existing) {
        if (this._mergeAthleteRecords(existing, athleteData)) {
          this._indexDatabaseAthleteRecord(existing);
          changed = true;
        }
      } else {
        const copy = this._cloneAthleteRecord(athleteData);
        this.databaseState.athletes.push(copy);
        this._indexDatabaseAthleteRecord(copy);
        changed = true;
      }
    }
    if (changed) {
      this.databaseState.initialized = true;
      this.databaseState.lastUpdate = Date.now();
      if (this.state) {
        this.state.athletes = this.databaseState.athletes;
        this.state.lastUpdate = Date.now();
      }
    }
    this._verifySessionAthleteKeys(fopName);
  }
  /**
   * TEMPORARY DEBUG: Verify all session athletes can be found in database by key
   * This helps debug key matching issues between session and database athletes
   */
  _verifySessionAthleteKeys(fopName) {
    const update = this.fopUpdates[fopName];
    const sessionAthletes = update?.sessionAthletes;
    if (!Array.isArray(sessionAthletes) || sessionAthletes.length === 0) {
      return;
    }
    if (!this.databaseAthleteIndex || this.databaseAthleteIndex.size === 0) {
      logger.debug(`[Hub DEBUG] No database athletes indexed yet`);
      return;
    }
    let matched = 0;
    let unmatched = 0;
    const unmatchedKeys = [];
    for (const sessionAthlete of sessionAthletes) {
      let key;
      if (sessionAthlete?.athlete?.key) {
        key = this._normalizeAthleteKey(sessionAthlete.athlete.key);
      } else if (sessionAthlete?.key) {
        key = this._normalizeAthleteKey(sessionAthlete.key);
      }
      if (!key) continue;
      const dbAthlete = this.databaseAthleteIndex.get(key);
      if (dbAthlete) {
        matched++;
      } else {
        unmatched++;
        const name = sessionAthlete?.displayInfo?.fullName || sessionAthlete?.athlete?.lastName || "Unknown";
        unmatchedKeys.push({ key, name });
      }
    }
    if (unmatched > 0) {
      logger.debug(`[Hub DEBUG] Session→Database key matching for FOP ${fopName}: ${matched} matched, ${unmatched} UNMATCHED`);
      logger.debug(`[Hub DEBUG] Unmatched athletes:`, unmatchedKeys.slice(0, 5).map((u) => `${u.name} (key=${u.key})`).join(", "));
      logger.debug(
        `[Hub DEBUG] Database has ${this.databaseAthleteIndex.size} athletes indexed. Sample keys:`,
        Array.from(this.databaseAthleteIndex.keys()).slice(0, 5)
      );
    } else if (matched > 0) {
      logger.debug(`[Hub DEBUG] ✓ All ${matched} session athletes match database by key`);
    }
  }
  _ensureDatabaseContainers(update = null) {
    if (!this.databaseState || typeof this.databaseState !== "object") {
      this.databaseState = {
        competition: update?.competition || {
          name: update?.competitionName || this.state?.competition?.name || "Competition"
        },
        athletes: [],
        championships: [],
        championshipMap: {},
        teams: [],
        initialized: false,
        lastUpdate: Date.now()
      };
    }
    if (!Array.isArray(this.databaseState.athletes)) {
      this.databaseState.athletes = [];
    }
    if (!Array.isArray(this.databaseState.teams)) {
      this.databaseState.teams = [];
    }
    if (!Array.isArray(this.databaseState.championships)) {
      this.databaseState.championships = [];
    }
    if (!this.databaseState.championshipMap || typeof this.databaseState.championshipMap !== "object") {
      this.databaseState.championshipMap = {};
    }
    if (!(this.databaseAthleteIndex instanceof Map)) {
      this.databaseAthleteIndex = /* @__PURE__ */ new Map();
    }
    if (!(this.databaseTeamMap instanceof Map)) {
      this.databaseTeamMap = /* @__PURE__ */ new Map();
    }
  }
  _mergeAthleteRecords(target, source) {
    if (!target || !source) {
      return false;
    }
    let changed = false;
    for (const [key, value] of Object.entries(source)) {
      if (target[key] !== value) {
        target[key] = value;
        changed = true;
      }
    }
    return changed;
  }
  _cloneAthleteRecord(record) {
    if (!record || typeof record !== "object") {
      return record;
    }
    if (typeof structuredClone === "function") {
      return structuredClone(record);
    }
    return JSON.parse(JSON.stringify(record));
  }
  _indexDatabaseAthleteRecord(athlete) {
    if (!athlete) {
      return;
    }
    const key = this._normalizeAthleteKey(athlete?.key);
    if (key) {
      this.databaseAthleteIndex.set(key, athlete);
    }
  }
  _normalizeAthleteKey(key) {
    if (key === null || key === void 0) {
      return null;
    }
    if (typeof key === "number") {
      return key.toString();
    }
    if (typeof key === "string") {
      const trimmed = key.trim();
      return trimmed.length > 0 ? trimmed : null;
    }
    return null;
  }
  _resolveAthleteByKey(update, key) {
    if (!update) {
      return null;
    }
    const normalizedKey = this._normalizeAthleteKey(key);
    if (!normalizedKey) {
      return null;
    }
    if (update._sessionAthletesByKey && update._sessionAthletesByKey[normalizedKey]) {
      return update._sessionAthletesByKey[normalizedKey];
    }
    if (Array.isArray(update.sessionAthletes)) {
      const found = update.sessionAthletes.find((ath) => {
        const candidate = ath?.key ?? ath?.id ?? ath?.athlete?.key ?? ath?.athlete?.id ?? ath?.athleteKey;
        return this._normalizeAthleteKey(candidate) === normalizedKey;
      });
      if (found) {
        update._sessionAthletesByKey = update._sessionAthletesByKey || {};
        update._sessionAthletesByKey[normalizedKey] = found;
        return found;
      }
    }
    return null;
  }
  _findNeighborKeyInOrder(update, offset = 1) {
    const entries = update?.liftingOrderAthletes;
    if (!Array.isArray(entries) || entries.length === 0 || !offset) {
      return null;
    }
    const athleteEntries = entries.filter((entry) => entry && !entry.isSpacer);
    const normalizedCurrent = this._normalizeAthleteKey(update.currentAthleteKey);
    if (!normalizedCurrent) {
      return null;
    }
    const currentIndex = athleteEntries.findIndex((entry) => {
      const key = this._normalizeAthleteKey(entry?.athleteKey ?? entry?.key);
      return key && key === normalizedCurrent;
    });
    if (currentIndex === -1) {
      return null;
    }
    const neighbor = athleteEntries[currentIndex + offset];
    return neighbor?.athleteKey ?? neighbor?.key ?? null;
  }
  _composeFullName(athlete, dbAthlete) {
    const last = athlete.lastName || dbAthlete?.lastName || "";
    const first = athlete.firstName || dbAthlete?.firstName || "";
    if (last && first) {
      return `${last}, ${first}`;
    }
    if (last) {
      return last;
    }
    if (first) {
      return first;
    }
    return athlete.fullName || dbAthlete?.fullName || "";
  }
  _resolveTeamName(athlete, dbAthlete) {
    if (athlete.teamName) {
      return athlete.teamName;
    }
    if (dbAthlete?.teamName) {
      return dbAthlete.teamName;
    }
    const teamId = athlete.team ?? dbAthlete?.team;
    if (teamId === null || teamId === void 0) {
      return null;
    }
    return this._getTeamNameById(teamId);
  }
  _getDatabaseAthleteByKey(key) {
    if (!this.databaseAthleteIndex || this.databaseAthleteIndex.size === 0) {
      return null;
    }
    const normalizedKey = this._normalizeAthleteKey(key);
    if (!normalizedKey) {
      return null;
    }
    return this.databaseAthleteIndex.get(normalizedKey) || null;
  }
  _getTeamNameById(teamId) {
    if (teamId === null || teamId === void 0) {
      return null;
    }
    if (!this.databaseTeamMap || this.databaseTeamMap.size === 0) {
      return null;
    }
    const normalizedId = typeof teamId === "number" ? teamId.toString() : `${teamId}`;
    return this.databaseTeamMap.get(normalizedId) || null;
  }
  _reindexDatabaseAthletes() {
    this.databaseAthleteIndex = /* @__PURE__ */ new Map();
    this.databaseTeamMap = /* @__PURE__ */ new Map();
    const athletes = this.databaseState?.athletes;
    if (Array.isArray(athletes)) {
      for (const athlete of athletes) {
        this._indexDatabaseAthleteRecord(athlete);
      }
    }
    const teams = this.databaseState?.teams || this.databaseState?.database?.teams;
    if (Array.isArray(teams)) {
      for (const team of teams) {
        if (!team) continue;
        if (team.id === null || team.id === void 0) continue;
        const id = team.id.toString();
        this.databaseTeamMap.set(id, team.name || team.fullName || team.code || null);
      }
    }
  }
  /**
   * Cache translation map for a specific locale
   * @param {string} locale - Language locale code (e.g., 'en', 'fr', 'es', 'fr-CA', 'es-AR')
   * @param {object} translationMap - Map of translation keys to display strings
   * 
   * Implements locale fallback merging (like Java's ResourceBundle):
   * - When caching 'fr-CA' with 10 keys, merges with 'fr' (1300 keys) if available
   * - Result: fr-CA has 1310 keys (10 regional + 1300 from base)
   * - Also handles reverse: if 'fr' cached after 'fr-CA', updates all 'fr-*' variants
   */
  /**
   * Decode HTML entities in translation strings
   * Converts: &amp; → &, &nbsp; → non-breaking space, &ndash; → –, etc.
   * @param {string} str - String with HTML entities
   * @returns {string} Decoded string with Unicode characters
   */
  decodeHTMLEntities(str) {
    if (typeof str !== "string") return str;
    const entities = {
      "&amp;": "&",
      "&lt;": "<",
      "&gt;": ">",
      "&quot;": '"',
      "&apos;": "'",
      "&#39;": "'",
      "&nbsp;": " ",
      // Non-breaking space (U+00A0)
      "&ndash;": "–",
      "&mdash;": "—",
      "&hellip;": "…",
      "&copy;": "©",
      "&reg;": "®",
      "&trade;": "™"
    };
    let result = str;
    for (const [entity, char] of Object.entries(entities)) {
      result = result.replace(new RegExp(entity, "g"), char);
    }
    return result;
  }
  setTranslations(locale = "en", translationMap) {
    if (!translationMap || typeof translationMap !== "object") {
      logger.warn(`[Hub] Invalid translation map for locale '${locale}'`);
      return;
    }
    const hadTranslations = Object.keys(this.translations).length > 0;
    const keyCount = Object.keys(translationMap).length;
    const decodedMap = {};
    for (const [key, value] of Object.entries(translationMap)) {
      decodedMap[key] = this.decodeHTMLEntities(value);
    }
    const isNew = !this.translations[locale];
    const localeStr = String(locale || "en");
    const baseLocale = localeBaseLanguage(localeStr);
    let mergedMap = decodedMap;
    if (baseLocale && this.translations[baseLocale]) {
      const baseTranslations = this.translations[baseLocale];
      const baseKeyCount = Object.keys(baseTranslations).length;
      mergedMap = { ...baseTranslations, ...decodedMap };
      if (process.env.HUB_LOG_TRANSLATIONS === "true") {
        logger.log(`[Hub] � Merging regional '${locale}' (${keyCount} keys) + base '${baseLocale}' (${baseKeyCount} keys) → ${Object.keys(mergedMap).length} total`);
      }
    }
    this.translations[locale] = mergedMap;
    const finalKeyCount = Object.keys(mergedMap).length;
    if (isNew) {
      if (process.env.HUB_LOG_TRANSLATIONS === "true") {
        logger.log(`[Hub] Cached locale '${locale}': ${finalKeyCount} keys`);
      }
      if (!hadTranslations && locale === "en") {
        if (process.env.HUB_LOG_TRANSLATIONS === "true") {
          logger.log(`[Hub] ✅ TRANSLATIONS INITIALIZED - locale: ${locale}, ${finalKeyCount} keys`);
        }
      } else if (!hadTranslations) {
        if (process.env.HUB_LOG_TRANSLATIONS === "true") {
          logger.log(`[Hub] ✅ TRANSLATIONS INITIALIZED - locale: ${locale}, ${finalKeyCount} keys`);
        }
      }
    } else if (!hadTranslations && Object.keys(this.translations).length > 0) {
      const totalLocales = Object.keys(this.translations).length;
      if (process.env.HUB_LOG_TRANSLATIONS === "true") {
        logger.log(`[Hub] ✅ TRANSLATIONS UPDATED - ${totalLocales} locales available`);
      }
    }
    if (!baseLocale) {
      const currentLocales = Object.keys(this.translations);
      for (const existingLocale of currentLocales) {
        if (localeBaseLanguage(existingLocale) === locale) {
          const regionalTranslations = this.translations[existingLocale];
          const updatedRegional = { ...decodedMap, ...regionalTranslations };
          this.translations[existingLocale] = updatedRegional;
        }
      }
    }
  }
  /**
   * Mark translations as complete after all locales have been processed.
   * This is called by binary-handler.js after the entire translations.json is processed.
   * Only this method should trigger the HUB READY event for translations.
   * 
   * @param {number} localesCount - Number of locales that were processed
   */
  markTranslationsComplete(localesCount) {
    if (Object.keys(this.translations).length > 0) {
      this.translationsReady = true;
      this._fulfillResource("translations_zip");
      logger.log(`[Hub] ✅ Translations loaded: ${Object.keys(this.translations).length} locales`);
      this._invalidateAllFopCaches();
      if (this.isReady()) {
        logger.log("[Hub] ✅ HUB READY - Database and translations loaded");
        this.emit("hub:ready");
        this.emit("hub_ready_broadcast", {
          message: "Hub ready - database and translations loaded",
          timestamp: Date.now()
        });
        this.broadcast({
          type: "hub_ready",
          message: "Hub ready - database and translations loaded",
          timestamp: Date.now()
        });
      }
    }
  }
  /**
   * Set translations ready flag (alias for markTranslationsComplete for binary-handler compatibility)
   * @param {boolean} ready - Whether translations are ready
   */
  setTranslationsReady(ready) {
    if (ready) {
      this._fulfillResource("translations_zip");
      this.markTranslationsComplete(Object.keys(this.translations).length);
    } else {
      this.translationsReady = false;
    }
  }
  /**
   * Get last translations checksum (for binary-handler caching)
   * @returns {string|null}
   */
  getLastTranslationsChecksum() {
    return this.lastTranslationsChecksum;
  }
  /**
   * Set last translations checksum (for binary-handler caching)
   * @param {string} checksum - Translations checksum
   */
  setLastTranslationsChecksum(checksum) {
    this.lastTranslationsChecksum = checksum;
  }
  /**
   * Set flags ready state (for binary-handler compatibility)
   * @param {boolean} ready - Whether flags are ready
   */
  setFlagsReady(ready) {
    this.flagsReady = ready;
    this.flagsLoaded = ready;
    if (ready) {
      this._fulfillResource("flags_zip");
      logger.info("[Hub] ✅ Flags loaded and ready");
    }
  }
  /**
   * Set logos ready state (for binary-handler compatibility)
   * @param {boolean} ready - Whether logos are ready
   */
  setLogosReady(ready) {
    this.logosReady = ready;
    this.logosLoaded = ready;
    if (ready) {
      this._fulfillResource("logos_zip");
      logger.info("[Hub] ✅ Logos loaded and ready");
    }
  }
  /**
   * Set pictures ready state (for binary-handler compatibility)
   * @param {boolean} ready - Whether pictures are ready
   */
  setPicturesReady(ready) {
    this.picturesReady = ready;
    this.picturesLoaded = ready;
    if (ready) {
      this._fulfillResource("pictures_zip");
      logger.info("[Hub] ✅ Pictures loaded and ready");
    }
  }
  /**
   * Set gamx ready state (for binary-handler compatibility)
   * @param {boolean} ready - Whether the GAMX parameter tables are ready
   */
  setGamxReady(ready) {
    this.gamxReady = ready;
    this.gamxLoaded = ready;
    if (ready) {
      this._fulfillResource("gamx_zip");
      logger.info("[Hub] ✅ GAMX parameters loaded and ready");
    }
  }
  /**
   * Set database state (for binary-handler compatibility)
   * @param {object} database - Database state object
   */
  setDatabaseState(database) {
    this._fulfillResource("database");
    this.databaseState = {
      ...database,
      lastUpdate: Date.now(),
      initialized: true
    };
    this._reindexDatabaseAthletes();
  }
  /**
   * Get cached translations for a specific locale
   * OWLCMS sends locale keys with underscores ('fr_CA', 'es_419', 'zh_HANT');
   * hyphenated requests ('fr-CA') are also accepted.
   * Implements fallback chain:
   * 1. Exact match (e.g., 'fr_CA')
   * 2. Same locale with the other separator (e.g., 'fr_CA' for 'fr-CA')
   * 3. Base language (e.g., 'fr' from 'fr_CA')
   * 4. English fallback (e.g., 'en')
   * 
   * @param {string} locale - Language locale code (default 'en')
   * @returns {object|null} Translation map with fallback chain applied
   */
  getTranslations({ locale = "en" } = {}) {
    const localeStr = String(locale || "en");
    if (this.translations[localeStr]) {
      return this.translations[localeStr];
    }
    const alternate = localeStr.includes("-") ? localeStr.replace(/-/g, "_") : localeStr.replace(/_/g, "-");
    if (alternate !== localeStr && this.translations[alternate]) {
      return this.translations[alternate];
    }
    const baseLanguage = localeBaseLanguage(localeStr);
    if (baseLanguage) {
      if (this.translations[baseLanguage]) {
        logger.log(`[Hub] Locale '${localeStr}' not found, falling back to base language '${baseLanguage}'`);
        return this.translations[baseLanguage];
      }
    }
    if (localeStr !== "en" && this.translations["en"]) {
      logger.log(`[Hub] Locale '${localeStr}' not found, falling back to English`);
      return this.translations["en"];
    }
    if (locale !== "en") {
      logger.warn(`[Hub] No translations available for locale '${locale}' (no fallback options)`);
    }
    return {};
  }
  /**
   * Translate a key using locale fallback chain
   * Returns '!Key' if translation is not found (makes missing translations visible)
   * 
   * Fallback order:
   * 1. Exact locale match (e.g., 'fr-CA')
   * 2. Base language (e.g., 'fr')
   * 3. English fallback
   * 4. '!Key' pattern for missing keys
   * 
   * @param {string} key - Translation key (e.g., 'Scoreboard.Start')
   * @param {string} locale - Language locale code (default 'en')
   * @returns {string} Translated string or '!Key' if not found
   */
  translate(key, locale = "en") {
    if (!key) return "";
    const translationMap = this.getTranslations({ locale });
    return translationMap[key] ?? `!${key}`;
  }
  /**
   * Get all available translation locales
   * @returns {Array<string>} Array of locale codes (e.g., ['en', 'fr', 'es'])
   */
  getAvailableLocales() {
    return Object.keys(this.translations).sort();
  }
  /**
   * Mark flags data as loaded so we don't keep requesting them
   */
  markFlagsLoaded() {
    if (!this.flagsLoaded) {
      this.flagsLoaded = true;
      this.flagsReady = true;
      this._fulfillResource("flags_zip");
      logger.log("[Hub] ✅ Flags ZIP processed and cached");
    }
  }
  /**
   * Mark logos data as loaded so we don't keep requesting them
   */
  markLogosLoaded() {
    if (!this.logosLoaded) {
      this.logosLoaded = true;
      this.logosReady = true;
      this._fulfillResource("logos_zip");
      logger.log("[Hub] ✅ Logos ZIP processed and cached");
    }
  }
  /**
   * Get category-to-ageGroup mapping for all active age groups
   * Returns a Map: categoryCode -> ageGroup object
   * This map is cached and only rebuilt when database changes
   * @returns {Map<string, object>} Map of category codes to their parent age group
   */
  getCategoryToAgeGroupMap() {
    const currentChecksum = this.databaseState?.databaseChecksum || this.databaseState?.lastUpdate || Date.now();
    if (this._catToAgeGroupMap && this._catToAgeGroupMapChecksum === currentChecksum) {
      return this._catToAgeGroupMap;
    }
    logger.log("[Hub] Building category-to-ageGroup map from database");
    const map = /* @__PURE__ */ new Map();
    const ageGroups = this.databaseState?.ageGroups || [];
    ageGroups.forEach((ag) => {
      if (ag.active === false) return;
      (ag.categories || []).forEach((cat) => {
        const codes = [];
        if (cat.code) codes.push(String(cat.code));
        if (cat.categoryCode) codes.push(String(cat.categoryCode));
        if (cat.id !== void 0 && cat.id !== null) codes.push(String(cat.id));
        codes.forEach((code) => {
          if (code) {
            map.set(code, ag);
          }
        });
      });
    });
    this._catToAgeGroupMap = map;
    this._catToAgeGroupMapChecksum = currentChecksum;
    return map;
  }
  _trackPendingResources(resources, options = {}) {
    if (!Array.isArray(resources)) return;
    const now = Date.now();
    for (const resource of resources) {
      const existing = this._pendingResources.get(resource);
      if (!existing) {
        this._pendingResources.set(resource, { retryCount: 0, gaveUp: false, requestedAt: 0, nextRetryAt: now + RESOURCE_RETRY_BASE_MS, requestOptions: options });
      } else if (existing.gaveUp) {
        existing.gaveUp = false;
        existing.retryCount = 0;
        existing.requestedAt = 0;
        existing.nextRetryAt = now + RESOURCE_RETRY_BASE_MS;
        existing.requestOptions = options;
      } else if (Object.keys(options).length > 0) {
        existing.requestOptions = options;
      }
    }
    if (this._requestResourcesCallback && this._hasActivePendingResources()) this._ensureResourceRetryLoop();
  }
  /** true when the resource has been asked for and is still awaited (not abandoned) */
  _isRequestInFlight(resource) {
    const info = this._pendingResources.get(resource);
    return Boolean(info && !info.gaveUp && info.requestedAt > 0);
  }
  /** Record that a request for these resources left for OWLCMS: the retry loop waits before asking again. */
  _markRequested(resources) {
    const now = Date.now();
    for (const resource of resources) {
      const info = this._pendingResources.get(resource);
      if (!info) continue;
      info.requestedAt = now;
      info.nextRetryAt = now + Math.min(RESOURCE_RETRY_BASE_MS * 2 ** info.retryCount, RESOURCE_RETRY_MAX_BACKOFF_MS);
    }
  }
  _fulfillResource(resource) {
    this._pendingResources.delete(resource);
    if (!this._hasActivePendingResources()) this._stopResourceRetryLoop();
  }
  _hasActivePendingResources() {
    for (const info of this._pendingResources.values()) {
      if (!info.gaveUp) return true;
    }
    return false;
  }
  _ensureResourceRetryLoop() {
    if (this._resourceRetryTimer) return;
    this._resourceRetryTimer = setInterval(() => {
      const now = Date.now();
      const toRetry = [];
      for (const [resource, info] of this._pendingResources) {
        if (info.gaveUp) continue;
        if (now >= info.nextRetryAt) {
          toRetry.push(resource);
        }
      }
      if (toRetry.length > 0 && this._requestResourcesCallback) {
        logger.warn(`[Hub] Retrying unfulfilled resources: ${toRetry.join(", ")}`);
        const groupedRetries = /* @__PURE__ */ new Map();
        for (const resource of toRetry) {
          const info = this._pendingResources.get(resource);
          const options = info?.requestOptions || {};
          const key = JSON.stringify(options);
          if (!groupedRetries.has(key)) groupedRetries.set(key, { resources: [], options });
          groupedRetries.get(key).resources.push(resource);
        }
        for (const { resources, options } of groupedRetries.values()) {
          const sent = this._requestResourcesCallback(resources, options);
          if (!sent) continue;
          for (const resource of resources) {
            const info = this._pendingResources.get(resource);
            if (!info) continue;
            info.retryCount++;
            info.requestedAt = now;
            if (info.retryCount >= RESOURCE_MAX_RETRIES) {
              info.gaveUp = true;
              logger.error(`[Hub] Giving up on resource '${resource}' after ${info.retryCount} retries (will retry if requested again)`);
            } else {
              const backoff = Math.min(
                RESOURCE_RETRY_BASE_MS * 2 ** info.retryCount,
                RESOURCE_RETRY_MAX_BACKOFF_MS
              );
              info.nextRetryAt = now + backoff;
            }
          }
        }
      }
      if (!this._hasActivePendingResources()) this._stopResourceRetryLoop();
    }, RESOURCE_RETRY_POLL_MS);
  }
  _stopResourceRetryLoop() {
    if (!this._resourceRetryTimer) return;
    clearInterval(this._resourceRetryTimer);
    this._resourceRetryTimer = null;
  }
  refresh() {
    logger.log("[Hub] Forcing refresh - clearing ALL state (database, session, translations, flags)");
    this._protocolError = null;
    this.state = null;
    this.databaseState = null;
    this.fopUpdates = {};
    this.decisionBlocks = {};
    this._pendingResources.clear();
    this._stopResourceRetryLoop();
    this.databaseAthleteIndex = /* @__PURE__ */ new Map();
    this.databaseTeamMap = /* @__PURE__ */ new Map();
    this.lastDatabaseChecksum = null;
    this.lastDatabaseLoad = 0;
    this.flagsLoaded = false;
    this.flagsReady = false;
    this.logosLoaded = false;
    this.logosReady = false;
    this.picturesLoaded = false;
    this.picturesReady = false;
    this.gamxLoaded = false;
    this.gamxReady = false;
    this.translations = {};
    this.lastTranslationsChecksum = null;
    this.translationsReady = false;
    this.emit("waiting", {
      message: "Waiting for competition data...",
      timestamp: Date.now()
    });
    this._hasConfirmedFops = false;
    this.broadcast({
      type: "waiting",
      message: "Waiting for competition data...",
      timestamp: Date.now()
    });
  }
  /**
   * Compute team rankings (hub-specific logic)
   */
  getTeamRankings() {
    if (!this.state?.athletes) return [];
    const teamScores = {};
    for (const athlete of this.state.athletes) {
      if (!athlete.team || !athlete.total) continue;
      if (!teamScores[athlete.team]) {
        teamScores[athlete.team] = {
          name: athlete.team,
          athletes: [],
          totalScore: 0
        };
      }
      teamScores[athlete.team].athletes.push(athlete);
    }
    for (const team of Object.values(teamScores)) {
      const sorted = team.athletes.filter((a) => a.total > 0).sort((a, b) => b.total - a.total);
      const top3 = sorted.slice(0, 3);
      team.totalScore = top3.reduce((sum, a) => sum + a.total, 0);
      team.topAthletes = top3;
    }
    return Object.values(teamScores).sort((a, b) => b.totalScore - a.totalScore);
  }
  /**
   * Parse full competition database from OWLCMS
   * This handles the complete competition state sent via /database endpoint
   * Automatically detects V1 (legacy) or V2 (new) format and routes to appropriate parser
   */
  parseFullCompetitionData(params) {
    logger.log("[Hub] Parsing full competition database");
    let result;
    result = parseV2Database(params);
    if (!result) {
      logger.error("[Hub] Failed to parse competition data");
      return null;
    }
    return result;
  }
}
if (!globalThis.__competitionHub) {
  globalThis.__competitionHub = new CompetitionHub();
}
globalThis.__viteReady = true;
const competitionHub$1 = globalThis.__competitionHub;
if (!competitionHub$1.hasConfirmedFops) {
  competitionHub$1.hasConfirmedFops = () => competitionHub$1._hasConfirmedFops;
}
const COUNTRY_CODE_MAP_FILE_NAME = "country-code-map.json";
let cachedCountryCodeMap = null;
const EMPTY_COUNTRY_CODE_MAP = {
  countryToIoc: {},
  normalizedCountryToIoc: {},
  iocToCountry: {},
  isoToCountry: {},
  isoToIoc: {},
  flagAliasToCode: {},
  normalizedFlagAliasToCode: {},
  flagCodeToName: {},
  subdivisionCodeToName: {}
};
function resolveLocalMappingsPath() {
  const hub = globalThis.__competitionHub;
  const baseDir = typeof hub?.getLocalFilesDir === "function" && hub.getLocalFilesDir() ? hub.getLocalFilesDir() : path.join(process.cwd(), "local");
  return path.join(baseDir, "mappings", COUNTRY_CODE_MAP_FILE_NAME);
}
function normalizeCountryLookupKey(value) {
  return value.normalize("NFKD").replace(/[\u0300-\u036f]/g, "").replace(/['’]/g, "").replace(/&/g, " and ").replace(/\([^)]*\)/g, " ").replace(/[^a-zA-Z0-9]+/g, " ").trim().toLowerCase();
}
function getCountryCodeMap() {
  if (!cachedCountryCodeMap) {
    const localMappingsPath = resolveLocalMappingsPath();
    cachedCountryCodeMap = fs.existsSync(localMappingsPath) ? JSON.parse(fs.readFileSync(localMappingsPath, "utf8")) : EMPTY_COUNTRY_CODE_MAP;
  }
  return cachedCountryCodeMap;
}
function lookupFlagCode(value) {
  if (!value || typeof value !== "string") return null;
  const trimmedValue = value.trim();
  if (!trimmedValue) return null;
  const map = getCountryCodeMap();
  const upperValue = trimmedValue.toUpperCase();
  if (map.flagCodeToName[upperValue]) {
    return upperValue;
  }
  if (/^[A-Z0-9]{3}$/.test(upperValue) && map.isoToIoc[upperValue]) {
    return map.isoToIoc[upperValue];
  }
  return map.flagAliasToCode[trimmedValue] || map.normalizedFlagAliasToCode[normalizeCountryLookupKey(trimmedValue)] || null;
}
const __filename = fileURLToPath(import.meta.url);
path.dirname(__filename);
Buffer.from([165, 75, 69, 89]);
Buffer.from([165, 75, 69, 89]);
const FLAG_EXTENSIONS = [".svg", ".png", ".jpg", ".jpeg", ".gif", ".webp"];
function getAssetConfig() {
  const baseDir = competitionHub.getLocalFilesDir ? competitionHub.getLocalFilesDir() : path.join(process.cwd(), "local");
  const urlPrefix = competitionHub.getLocalUrlPrefix ? competitionHub.getLocalUrlPrefix() : "/local";
  const normalizedPrefix = urlPrefix.endsWith("/") ? urlPrefix.slice(0, -1) : urlPrefix;
  return {
    flagsDir: path.join(baseDir, "flags"),
    logosDir: path.join(baseDir, "logos"),
    picturesDir: path.join(baseDir, "pictures"),
    flagsPrefix: `${normalizedPrefix}/flags`,
    logosPrefix: `${normalizedPrefix}/logos`,
    picturesPrefix: `${normalizedPrefix}/pictures`
  };
}
function resolveCandidateFilePath(candidateNames, baseDir, urlPrefix) {
  for (const candidateName of candidateNames) {
    for (const extension of FLAG_EXTENSIONS) {
      const fileName = `${candidateName}${extension}`;
      if (fs.existsSync(path.join(baseDir, fileName))) {
        return `${urlPrefix}/${fileName}`;
      }
    }
  }
  const normalizedCandidates = new Set(candidateNames.map((candidateName) => candidateName.toLowerCase()));
  try {
    for (const entry of fs.readdirSync(baseDir, { withFileTypes: true })) {
      if (!entry.isFile()) continue;
      const parsedName = path.parse(entry.name);
      if (!FLAG_EXTENSIONS.includes(parsedName.ext.toLowerCase())) continue;
      if (normalizedCandidates.has(parsedName.name.toLowerCase())) {
        return `${urlPrefix}/${entry.name}`;
      }
    }
  } catch (e) {
    return null;
  }
  return null;
}
function buildFileNameCandidates(name) {
  if (!name || typeof name !== "string") return [];
  const trimmedName = name.trim();
  if (!trimmedName) return [];
  const candidates = [];
  const seen = /* @__PURE__ */ new Set();
  function addCandidate(candidateName) {
    if (!candidateName || typeof candidateName !== "string") return;
    const trimmedCandidate = candidateName.trim();
    if (!trimmedCandidate || seen.has(trimmedCandidate)) return;
    seen.add(trimmedCandidate);
    candidates.push(trimmedCandidate);
  }
  addCandidate(trimmedName);
  addCandidate(trimmedName.toUpperCase());
  return candidates;
}
function resolveFilePath(name, baseDir, urlPrefix) {
  return resolveCandidateFilePath(buildFileNameCandidates(name), baseDir, urlPrefix);
}
function resolveFlagFilePath(name, baseDir, urlPrefix) {
  const candidates = buildFileNameCandidates(name);
  const flagCode = lookupFlagCode(name);
  if (flagCode) {
    candidates.push(flagCode);
  }
  return resolveCandidateFilePath(candidates, baseDir, urlPrefix);
}
function getFlagUrl({ teamName } = {}) {
  const { flagsDir, flagsPrefix } = getAssetConfig();
  const relativePath = resolveFlagFilePath(teamName, flagsDir, flagsPrefix.replace(/^\//, ""));
  return relativePath ? relativePath.startsWith("/") ? relativePath : `/${relativePath}` : null;
}
function getLogoUrl({ teamName } = {}) {
  const { logosDir, logosPrefix } = getAssetConfig();
  logger.trace("[asset-resolver] resolving logo url", { teamName, logosDir });
  const relativePath = resolveFilePath(teamName, logosDir, logosPrefix.replace(/^\//, ""));
  if (relativePath) {
    const url = relativePath.startsWith("/") ? relativePath : `/${relativePath}`;
    logger.trace("[asset-resolver] logo url resolved", { teamName, url });
    return url;
  }
  logger.trace("[asset-resolver] logo url not found", { teamName });
  return null;
}
function getPictureUrl({ athleteId } = {}) {
  const { picturesDir, picturesPrefix } = getAssetConfig();
  const relativePath = resolveFilePath(athleteId, picturesDir, picturesPrefix.replace(/^\//, ""));
  return relativePath ? relativePath.startsWith("/") ? relativePath : `/${relativePath}` : null;
}
function formatCategoryDisplay(category = "") {
  if (!category) return "";
  return String(category).replace(/>\s*(\d+(?:\.\d+)?)/g, "+$1").replace(/(\d+(?:\.\d+)?)\s*\+/g, "+$1");
}
const DEFAULT_RANK_LABELS = {
  dsq: "DSQ",
  dnq: "DNQ",
  dnf: "DNF",
  guest: "Guest",
  extra: "NC"
};
const NOT_LIFTING_START_NUMBER = -1;
const COMPETITION_TEMPLATE_NAME = "COMPETITION_TEMPLATE";
const CATEGORY_RANKINGS = /* @__PURE__ */ new Set(["snatch", "cleanJerk", "total", "medal", "custom"]);
function cleanTranslation(value, fallback) {
  if (typeof value !== "string") {
    return fallback;
  }
  const trimmed = value.trim();
  if (!trimmed || trimmed.startsWith("!")) {
    return fallback;
  }
  return trimmed;
}
function resolveRankLabels(translateFn) {
  if (typeof translateFn !== "function") {
    return { ...DEFAULT_RANK_LABELS };
  }
  const legacy = cleanTranslation(translateFn("Results.Extra/Invited"), null);
  return {
    dsq: cleanTranslation(translateFn("Results.DSQ"), DEFAULT_RANK_LABELS.dsq),
    dnq: cleanTranslation(translateFn("Results.DNQ"), DEFAULT_RANK_LABELS.dnq),
    dnf: cleanTranslation(translateFn("Results.DNF"), DEFAULT_RANK_LABELS.dnf),
    // OWLCMS 69.0 only has the combined Results.Extra/Invited key
    guest: cleanTranslation(translateFn("Results.Guest"), legacy ?? DEFAULT_RANK_LABELS.guest),
    extra: cleanTranslation(translateFn("Results.Extra"), legacy ?? DEFAULT_RANK_LABELS.extra)
  };
}
function buildCategoryLookup(ageGroups = []) {
  const map = /* @__PURE__ */ new Map();
  for (const ageGroup of ageGroups || []) {
    for (const category of ageGroup?.categories || []) {
      if (category?.code) {
        map.set(category.code, category);
      }
    }
  }
  return map;
}
function hasActualLiftValue(value) {
  return value !== null && value !== void 0 && String(value).trim() !== "";
}
function liftInteger(value) {
  if (typeof value === "number") {
    return Number.isInteger(value) ? value : null;
  }
  if (typeof value === "string" && /^[+-]?\d+$/.test(value.trim())) {
    return Number(value.trim());
  }
  return null;
}
function zeroIfInvalid(value) {
  return liftInteger(value) ?? 0;
}
function numericValue(value) {
  if (typeof value === "number") {
    return Number.isFinite(value) ? value : 0;
  }
  if (typeof value === "string") {
    const trimmed = value.trim();
    if (!trimmed || trimmed === "-") {
      return 0;
    }
    const num = Number(trimmed);
    return Number.isFinite(num) ? num : 0;
  }
  return 0;
}
function isTrueSetting(value) {
  return value === true || value === "true";
}
function snatchLifts(athlete) {
  return [athlete.snatch1ActualLift, athlete.snatch2ActualLift, athlete.snatch3ActualLift];
}
function cleanJerkLifts(athlete) {
  return [athlete.cleanJerk1ActualLift, athlete.cleanJerk2ActualLift, athlete.cleanJerk3ActualLift];
}
function getSnatchAttemptsDone(athlete) {
  if (!athlete) return 0;
  let count = 0;
  for (const lift of snatchLifts(athlete)) {
    if (hasActualLiftValue(lift)) {
      count++;
    } else {
      break;
    }
  }
  return count;
}
function getActuallyAttemptedLifts(athlete) {
  if (!athlete) return 0;
  return [...snatchLifts(athlete), ...cleanJerkLifts(athlete)].filter((lift) => zeroIfInvalid(lift) !== 0).length;
}
function bestLift(lifts) {
  return Math.max(0, ...lifts.map(zeroIfInvalid));
}
function hasRecordedValue(value) {
  return value !== null && value !== void 0 && value !== "";
}
function recordedOrComputed(raw, formatted, compute) {
  if (hasRecordedValue(raw)) return numericValue(raw);
  if (hasRecordedValue(formatted)) return numericValue(formatted);
  return compute();
}
function getTotal(athlete) {
  return recordedOrComputed(athlete.rawTotal, athlete.total, () => {
    const snatch = bestLift(snatchLifts(athlete));
    const cleanJerk = bestLift(cleanJerkLifts(athlete));
    return snatch === 0 || cleanJerk === 0 ? 0 : snatch + cleanJerk;
  });
}
function getBestSnatch(athlete) {
  return recordedOrComputed(athlete.rawBestSnatch, athlete.bestSnatch, () => bestLift(snatchLifts(athlete)));
}
function isSnatchedOut(athlete) {
  return getSnatchAttemptsDone(athlete) >= 3 && getBestSnatch(athlete) <= 0;
}
function sessionNameOf(athlete) {
  return athlete?.sessionName ?? athlete?.group ?? null;
}
function isNotLifting(athlete) {
  const startNumber = athlete?.startNumber;
  if (startNumber === null || startNumber === void 0 || Number(startNumber) !== NOT_LIFTING_START_NUMBER) {
    return false;
  }
  return numericValue(athlete.bodyWeight) < 0.01;
}
function isAthleteDone(athlete) {
  if (!athlete) return false;
  if (!sessionNameOf(athlete) || isNotLifting(athlete)) {
    return true;
  }
  return liftInteger(athlete.cleanJerk3ActualLift) !== null;
}
function getBaseEligibilityStatus(athlete) {
  if (athlete?.individualEligibilityStatus) {
    return athlete.individualEligibilityStatus;
  }
  return athlete?.eligibleForIndividualRanking === false ? "OOC_INVITED" : "ELIGIBLE";
}
function isRestrictedParticipation(status) {
  return typeof status === "string" && status.startsWith("OOC_");
}
function isDisqualification(status) {
  return typeof status === "string" && status.startsWith("DSQ_");
}
function isInsufficientTotal(status) {
  return typeof status === "string" && status.startsWith("DNF_");
}
function findCategoryChampionship(category, database) {
  const championships = database?.championships;
  if (!Array.isArray(championships)) {
    return null;
  }
  const championshipName = category?.code ? database.ageGroups?.find((ageGroup) => ageGroup?.categories?.some((entry) => entry?.code === category.code))?.championshipName : null;
  return championships.find((championship) => championshipName && championship?.name === championshipName) ?? championships.find((championship) => championship?.competitionTemplate === true || championship?.name === COMPETITION_TEMPLATE_NAME) ?? null;
}
function qualifyingTotalRequired(category, database, policy) {
  const exported = findCategoryChampionship(category, database)?.[policy];
  return exported === null || exported === void 0 || isTrueSetting(exported);
}
function isQualifyingTotalRequiredForRanking(category, database) {
  return qualifyingTotalRequired(category, database, "qualifyingTotalRequiredForRanking");
}
function isBelowQualifyingTotal(total, category) {
  const qualifyingTotal = numericValue(category?.qualifyingTotal);
  return qualifyingTotal > 0 && total < qualifyingTotal;
}
function hasNoTotal(athlete) {
  if (getActuallyAttemptedLifts(athlete) <= 0) {
    return false;
  }
  return isSnatchedOut(athlete) || isAthleteDone(athlete) && getTotal(athlete) <= 0;
}
function hasInsufficientQualifyingTotal(athlete, category) {
  if (!isAthleteDone(athlete)) {
    return false;
  }
  const total = getTotal(athlete);
  return total > 0 && isBelowQualifyingTotal(total, category);
}
function getEffectiveEligibilityStatus(athlete, category, database) {
  if (!athlete) {
    return "ELIGIBLE";
  }
  const baseStatus = getBaseEligibilityStatus(athlete);
  if (baseStatus !== "ELIGIBLE") {
    return baseStatus;
  }
  if (hasNoTotal(athlete)) {
    return "DNF_NO_TOTAL";
  }
  if (hasInsufficientQualifyingTotal(athlete, category) && isQualifyingTotalRequiredForRanking(category, database)) {
    return "DNF_INSUFFICIENT_TOTAL";
  }
  return baseStatus;
}
function getStatusLabel(status, labels = DEFAULT_RANK_LABELS) {
  if (status === "OOC_INVITED") {
    return labels.guest;
  }
  if (isRestrictedParticipation(status)) {
    return labels.extra;
  }
  if (isDisqualification(status)) {
    return labels.dsq;
  }
  if (status === "DNF_INSUFFICIENT_TOTAL") {
    return labels.dnq;
  }
  if (isInsufficientTotal(status)) {
    return labels.dnf;
  }
  return "";
}
function isCategoryFinished(category, unfinishedCategories) {
  const categoryName = category?.categoryName;
  return !categoryName || !unfinishedCategories?.has(categoryName);
}
function isRankFinishedWithZero(athlete, rankingType) {
  if (!athlete || !rankingType || getActuallyAttemptedLifts(athlete) <= 0) {
    return false;
  }
  if (rankingType === "snatch") {
    return getSnatchAttemptsDone(athlete) >= 3 || isAthleteDone(athlete);
  }
  if (rankingType === "cleanJerk") {
    return isAthleteDone(athlete);
  }
  return isAthleteDone(athlete) || isSnatchedOut(athlete);
}
function parseNumericRank(rank) {
  if (typeof rank === "number") {
    return Number.isFinite(rank) ? rank : NaN;
  }
  if (typeof rank === "string") {
    const trimmed = rank.trim();
    if (/^-?\d+$/.test(trimmed)) {
      return Number(trimmed);
    }
  }
  return NaN;
}
function formatRankDisplay({
  rank,
  rankingType,
  athlete,
  category,
  database,
  unfinishedCategories = null,
  labels,
  inProgress = "-",
  preserveNumericPositive = false
}) {
  const resolvedLabels = {
    dsq: labels?.dsq || DEFAULT_RANK_LABELS.dsq,
    dnq: labels?.dnq || DEFAULT_RANK_LABELS.dnq,
    dnf: labels?.dnf || DEFAULT_RANK_LABELS.dnf,
    guest: labels?.guest || DEFAULT_RANK_LABELS.guest,
    extra: labels?.extra || DEFAULT_RANK_LABELS.extra
  };
  if (athlete) {
    const status = getEffectiveEligibilityStatus(athlete, category, database);
    if (unfinishedCategories && CATEGORY_RANKINGS.has(rankingType) && !isCategoryFinished(category, unfinishedCategories)) {
      return isRestrictedParticipation(status) ? getStatusLabel(status, resolvedLabels) : "";
    }
    const totalRanking = rankingType !== "snatch" && rankingType !== "cleanJerk";
    if (isRestrictedParticipation(status) || isDisqualification(status) || isInsufficientTotal(status) && totalRanking) {
      return getStatusLabel(status, resolvedLabels);
    }
  }
  if (rank === null || rank === void 0 || rank === "") {
    return inProgress;
  }
  const numericRank = parseNumericRank(rank);
  if (!Number.isFinite(numericRank)) {
    return String(rank);
  }
  if (numericRank > 0) {
    return preserveNumericPositive ? numericRank : String(numericRank);
  }
  if (numericRank === 0) {
    return isRankFinishedWithZero(athlete, rankingType) ? resolvedLabels.dnf : inProgress;
  }
  return resolvedLabels.extra;
}
if (!globalThis.__competitionHub) {
  globalThis.__competitionHub = new CompetitionHub();
}
const competitionHub = globalThis.__competitionHub;
const index = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  DEFAULT_RANK_LABELS,
  buildCategoryLookup,
  compareIsoDateTimes,
  competitionHub,
  formatCategoryDisplay,
  formatIsoDate,
  formatIsoTime,
  formatRankDisplay,
  getEffectiveEligibilityStatus,
  getFlagUrl,
  getLogoUrl,
  getPictureUrl,
  getStatusLabel,
  isCategoryFinished,
  isoYear,
  logger,
  parseIsoDate,
  resolveRankLabels
}, Symbol.toStringTag, { value: "Module" }));

export { attemptsOf as A, formatLiftLabel as B, isJuryComplete as C, index as D, getPictureUrl as a, buildJuryReview as b, competitionHub as c, buildJuryReviewLabels as d, extractDecisionDisplayDefaults as e, formatJuryReview as f, getFlagUrl as g, extractTimerAndDecisionState as h, findSessionAthlete as i, isLiftAttempted as j, findDecisionLift as k, logger as l, getLogoUrl as m, compareIsoDateTimes as n, formatIsoTime as o, formatIsoDate as p, formatCategoryDisplay as q, buildDecisionBlockLabels as r, snapshotDecisionBlock as s, resolveRankLabels as t, buildCategoryLookup as u, formatRankDisplay as v, parseIsoDate as w, extractTimers as x, extractDecisionState as y, computeDisplayMode as z };
//# sourceMappingURL=index-In2huVvy.js.map
