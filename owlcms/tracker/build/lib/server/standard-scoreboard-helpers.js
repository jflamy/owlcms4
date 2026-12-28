/**
 * Shared server-side helpers for standard scoreboards
 * 
 * All standard scoreboards (lifting-order, session-results, rankings) share this base
 * implementation. They differ only in:
 * - scoreboardName: Display name
 * - dataSource: 'liftingOrder' | 'startOrder' 
 * - sortStrategy: 'none' | 'byRank' (for rankings scoreboard)
 */

import { competitionHub } from '../server/competition-hub.js';
import { waitingMessage } from '../server/home-page-texts.js';
import { extractRecordsFromUpdate } from '../server/records-extractor.js';
import { getFlagUrl } from '../server/flag-resolver.js';
import { buildCacheKey, registerCache } from '../server/cache-utils.js';
import { extractTimerAndDecisionState, extractDecisionDisplayDefaults } from '../server/timer-decision-helpers.js';
import { computeAttemptBarVisibility, hasCurrentAthlete } from '../server/attempt-bar-visibility.js';
import { extractDisplaySettings } from '../server/scoreboard-display-settings.js';
import {
	formatMessage,
	buildDecisionBlockLabels,
	snapshotDecisionBlock,
	resolveRankLabels,
	formatRankDisplay,
	buildCategoryLookup
} from '@owlcms/tracker-core/utils';

// Import hub-bound presentation helpers from shared module
import { 
	buildSessionInfo,
	buildAttemptLabel,
	inferGroupName,
	inferBreakMessage,
	extractCurrentAttempt,
	isBreakMode
} from '../server/attempt-bar-helpers.js';

// Re-export for consumers
export { buildSessionInfo, buildAttemptLabel, inferGroupName, inferBreakMessage, extractCurrentAttempt, isBreakMode };

// Shared cache for all standard scoreboards (keyed by scoreboard type + fop + options)
const scoreboardCache = new Map();
registerCache(scoreboardCache);

function resolveFlagUrl(source, teamName = source?.teamName) {
	return teamName ? getFlagUrl(teamName, true) : null;
}

function hasFeatureSwitch(databaseState, featureName) {
	const featureSwitches = databaseState?.config?.featureSwitches;
	if (typeof featureSwitches === 'string') {
		return featureSwitches
			.split(',')
			.map(entry => entry.trim())
			.filter(Boolean)
			.includes(featureName);
	}

	if (Array.isArray(featureSwitches)) {
		return featureSwitches.includes(featureName);
	}

	return false;
}

function getLeadersHeader(databaseState, lang) {
	const translationKey = hasFeatureSwitch(databaseState, 'medalistsAsLeaders')
		? 'Leaders'
		: 'Leaders.PreviousGroups';
	return competitionHub.translate(translationKey, lang);
}

/**
 * Configuration for standard scoreboard types
 */
export const SCOREBOARD_CONFIGS = {
	'lifting-order': {
		scoreboardName: 'Lifting Order',
		dataSource: 'liftingOrder',
		sortStrategy: 'none'  // Already sorted by OWLCMS
	},
	'session-results': {
		scoreboardName: 'Session Results',
		dataSource: 'startOrder',
		sortStrategy: 'none'  // Already sorted by OWLCMS
	},
	'rankings': {
		scoreboardName: 'Rankings',
		dataSource: 'startOrder',
		sortStrategy: 'byRank'  // Re-sort by totalRank or snatchRank
	},
	'attempt-bar': {
		scoreboardName: 'Attempt Bar',
		dataSource: 'liftingOrder',
		sortStrategy: 'none'  // Only needs current athlete
	}
};

/**
 * Get the full database state - SERVER-SIDE ONLY
 */
export function getDatabaseState() {
	return competitionHub.getDatabaseState();
}

/**
 * Get the latest UPDATE message for a specific FOP - SERVER-SIDE ONLY
 */
export function getFopUpdate(fopName = 'A') {
	return competitionHub.getFopUpdate({ fopName });
}

/**
 * Get formatted scoreboard data for SSR/API (SERVER-SIDE ONLY)
 * @param {string} scoreboardType - One of: 'lifting-order', 'session-results', 'rankings'
 * @param {string} fopName - FOP name (default: 'A')
 * @param {Object} options - User preferences (e.g., { showRecords: true })
 * @returns {Object} Formatted data ready for browser consumption
 */
export function getScoreboardData(scoreboardType, fopName = 'A', options = {}) {
	const config = SCOREBOARD_CONFIGS[scoreboardType];
	if (!config) {
		throw new Error(`Unknown scoreboard type: ${scoreboardType}`);
	}
	
	const fopUpdate = getFopUpdate(fopName);
	const databaseState = getDatabaseState();
	const showRecords = options.showRecords ?? true;
	const showDecisionSection = options.showDecisionSection !== false && options.showDecisionSection !== 'false';
	const showTopDecisions = options.showTopDecisions !== false && options.showTopDecisions !== 'false';
	const learningMode = process.env.LEARNING_MODE === 'true' ? 'enabled' : 'disabled';
	const sessionStatus = competitionHub.getSessionStatus({ fopName });
	
	// Get translations for requested language
	const lang = options.lang || options.language || 'en';
	const translations = competitionHub.getTranslations({ locale: lang });
	
	// Extract timer, break timer, decision, and display mode using shared helper
	const { timer, breakTimer, decision, displayMode, activeTimer } = extractTimerAndDecisionState(fopUpdate, lang);
	const decisionDisplayDefaults = extractDecisionDisplayDefaults(fopUpdate);
	const decisionBlock = fopUpdate?.decisionBlock || snapshotDecisionBlock(null);
	const decisionBlockOptions = {
		showStopwatch: decisionDisplayDefaults.decisionSectionStopwatch === true,
		showAgeGroups: decisionDisplayDefaults.decisionSectionShowAgeGroups === true
	};
	const currentAthleteAgeGroups = fopUpdate?.currentAthleteAgeGroups || '';
	
	// Determine if timer should be shown (active competition state)
	const hasActiveSession = fopUpdate?.fopState && fopUpdate.fopState !== 'INACTIVE';
	
	// Build sessionInfo using shared function (tracker translations, not OWLCMS sessionInfo)
	const sessionInfo = buildSessionInfo(fopUpdate, lang);
	
	const competition = {
		name: fopUpdate?.competitionName || databaseState?.competition?.name || 'Competition',
		fop: fopName,
		state: fopUpdate?.fopState || 'INACTIVE',
		session: fopUpdate?.sessionName || 'A',
		sessionInfo,
		liftsDone: fopUpdate?.liftsDone || '',
		showTimer: hasActiveSession,
		showWeight: true
	};
	
	// Get athlete entries based on data source
	let athleteEntries = getAthleteEntries(config.dataSource, fopName, fopUpdate);
	
	const mode = fopUpdate?.mode || 'WAIT';
	const inBreakState = isBreakMode(mode) || fopUpdate?.break === 'true' || fopUpdate?.break === true || fopUpdate?.fopState === 'BREAK';
	const hasLiveCurrentAthlete = !inBreakState && hasCurrentAthlete(fopUpdate, sessionStatus);
	const recordDisplay = hasLiveCurrentAthlete
		? extractRecordsFromUpdate(fopUpdate)
		: { records: [], personalRecords: null };
	const { records, personalRecords } = recordDisplay;
	const hasLiveRecordAttempt = fopUpdate?.recordKind !== 'attempt' || hasLiveCurrentAthlete;
	const recordStatus = fopUpdate?.recordKind && fopUpdate.recordKind !== 'none' && hasLiveRecordAttempt
		? {
			kind: fopUpdate.recordKind,
			message: fopUpdate.recordMessage || null
		}
		: null;
	
	// Build cache key - include all options (showRecords, lang, etc.)
	const cacheKey = buildCacheKey({ fopName, includeFop: true, opts: { ...options, type: scoreboardType } });
	
	// Extract current athlete using shared function
	let currentAttempt = extractCurrentAttempt(fopUpdate, lang);
	const hasRenderableFopState = Boolean(
		currentAttempt ||
		fopUpdate?.fullName ||
		fopUpdate?.sessionName ||
		fopUpdate?.groupName ||
		(fopUpdate?.fopState && fopUpdate.fopState !== 'INACTIVE') ||
		sessionStatus?.isDone
	);
	
	// Compute break title (group name) for break mode display
	const breakTitle = isBreakMode(mode) ? inferGroupName(fopUpdate, lang) : null;
	const breakTypeUpper = String(fopUpdate?.breakType || '').toUpperCase();
	const isJuryOrChallengeBreak = breakTypeUpper === 'JURY' || breakTypeUpper === 'CHALLENGE';
	const decisionBlockBreakText = isBreakMode(mode) && !isJuryOrChallengeBreak
		? inferBreakMessage(fopUpdate?.breakType, fopUpdate?.ceremonyType, lang)
		: '';
	const decisionBlockLabels = buildDecisionBlockLabels(translations);
	
	// Compute sessionStatusMessage
	let sessionStatusMessage = null;
	if (sessionStatus.isDone && fopUpdate?.fullName) {
		sessionStatusMessage = (fopUpdate.fullName || '').replace(/&ndash;/g, '\u2013').replace(/&mdash;/g, '\u2014');
	}

	// Compute attempt bar visibility based on session state.
	const attemptBarClass = computeAttemptBarVisibility(fopUpdate);

	// Calculate headers (pre-translated using hub's translate method with automatic !Key fallback)
	const headers = {
		start: competitionHub.translate('Scoreboard.Start', lang),
		name: competitionHub.translate('Name', lang),
		category: competitionHub.translate('Scoreboard.Category', lang),
		birth: competitionHub.translate('Scoreboard.Birth', lang),
		team: competitionHub.translate('Team', lang),
		snatch: competitionHub.translate('Snatch', lang),
		cleanJerk: competitionHub.translate('Clean_and_Jerk', lang),
		total: competitionHub.translate('Total', lang),
		age: competitionHub.translate('Age', lang),
		score: competitionHub.translate('Score', lang),
		deltaTop: competitionHub.translate('Scoreboard.DeltaTop', lang),
		deltaUp: competitionHub.translate('Scoreboard.DeltaUp', lang),
		rank: competitionHub.translate('Rank', lang),
		best: competitionHub.translate('Scoreboard.Best', lang),
		leaders: getLeadersHeader(databaseState, lang),
		records: competitionHub.translate('Scoreboard.records', lang),
		waitingNextSession: competitionHub.translate('Scoreboard.WaitingNextGroup', lang)
	};

	// Pre-translated strings for the client-side inactivity timeout overlay
	const inactivity = {
		title: competitionHub.translate('PublicResults.sessionExpiredTitle', lang),
		text: competitionHub.translate('PublicResults.sessionExpiredText', lang),
		reload: competitionHub.translate('PublicResults.sessionExpiredLabel', lang).replace('{0}', '').trim()
	};

	// Check cache
	if (scoreboardCache.has(cacheKey)) {
		const cached = scoreboardCache.get(cacheKey);
		// Overlay ALL volatile (per-update) fields on the cached grid. These reflect the
		// current FOP state and must never be served from the cached copy. attemptBarClass
		// is volatile too: the cache key has no state version, so without this overlay a
		// cached entry could show a stale attempt bar after the FOP goes INACTIVE.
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

	const stats = getCompetitionStats(databaseState);
	const rankContext = buildRankContext(databaseState, lang);
	const leaders = extractLeaders(fopUpdate, rankContext);
	
	// Return waiting status if no athletes
	if (athleteEntries.length === 0) {
		const status = hasRenderableFopState ? 'ready' : 'waiting';
		const message = hasRenderableFopState ? null : waitingMessage(lang);

		return {
			scoreboardName: config.scoreboardName,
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
			status,
			message,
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
	
	// Process athletes with flags and normalized arrays
	let athletesWithFlags = processAthletes(athleteEntries, rankContext);
	
	// Apply sort strategy if needed
	if (config.sortStrategy === 'byRank') {
		athletesWithFlags = sortByRank(athletesWithFlags);
	}

	// Calculate layout
	const hasData = !!(fopUpdate || databaseState);
	const status = hasData ? 'ready' : 'waiting';
	const message = hasData ? null : waitingMessage(lang);
	
	const maxTeamNameLength = Math.max(0, ...athletesWithFlags
		.filter(a => !a.isSpacer)
		.map(a => (a.teamName || '').length)
	);
	const compactTeamColumn = maxTeamNameLength < 7;
	
	const { resultRows, leaderRows, gridTemplateRows } = calculateGridLayout(athletesWithFlags, leaders);
	
	const result = {
		scoreboardName: config.scoreboardName,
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
		sortedAthletes: athletesWithFlags, // Primary array for display
		// liftingOrderAthletes: athletesWithFlags,  // Remove duplicate
		// startOrderAthletes: athletesWithFlags,   // Remove duplicate  
		// rankedAthletes: athletesWithFlags,       // Remove duplicate
		leaders,
		stats,
		displaySettings: extractDisplaySettings(fopUpdate, athletesWithFlags, leaders, options),
		isBreak: fopUpdate?.break === 'true' || false,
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
		headers, // Include pre-translated headers (only ~150 bytes)
		inactivity // Pre-translated inactivity-timeout overlay strings
	};
	
	// Cache result (excluding volatile fields)
	scoreboardCache.set(cacheKey, {
		scoreboardName: result.scoreboardName,
		competition: result.competition,
		sortedAthletes: result.sortedAthletes, // Only cache primary array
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
		headers: result.headers, // Cache only pre-translated headers
		inactivity: result.inactivity // Cache inactivity overlay strings
	});
	
	// Cleanup old cache entries
	// Null out large objects before deletion to help V8 GC
	if (scoreboardCache.size > 10) {
		const firstKey = scoreboardCache.keys().next().value;
		const expiredEntry = scoreboardCache.get(firstKey);
		if (expiredEntry) {
			// Null out large arrays to help GC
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

/**
 * Get athlete entries based on data source
 */
function getAthleteEntries(dataSource, fopName, fopUpdate) {
	let entries = [];
	
	try {
		if (dataSource === 'liftingOrder') {
			entries = competitionHub.getLiftingOrderEntries({ fopName, includeSpacers: true }) || [];
		} else {
			entries = competitionHub.getStartOrderEntries({ fopName, includeSpacers: true }) || [];
		}
	} catch (err) {
		entries = [];
	}

	// Backwards compatibility fallback
	if ((!Array.isArray(entries) || entries.length === 0) && fopUpdate) {
		let raw;
		if (dataSource === 'liftingOrder') {
			raw = fopUpdate?.liftingOrderAthletes ?? fopUpdate?.liftingOrderKeys ?? [];
		} else {
			raw = fopUpdate?.startOrderAthletes ?? fopUpdate?.startOrderKeys ?? [];
		}
		
		if (typeof raw === 'string') {
			try { raw = JSON.parse(raw); } catch (e) { raw = []; }
		}
		
		if (Array.isArray(raw) && raw.length > 0) {
			entries = raw.map(e => {
				if (!e) return { isSpacer: true };
				if (typeof e === 'object' && (e.isSpacer || e.type === 'spacer')) return { isSpacer: true };
				if (typeof e === 'string' || typeof e === 'number') return { athleteKey: e };
				if (e.athlete || e.athleteKey || e.key) {
					return { 
						athlete: e.athlete || null, 
						athleteKey: e.athleteKey || e.key || null, 
						classname: e.classname || e.className || '',
						...e
					};
				}
				return e;
			});
		}
	}
	
	return entries;
}

/**
 * Strip athlete object to only display fields needed by browser
 * Reduces payload size by ~80% (from ~4KB to ~800 bytes per athlete)
 */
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
	const categoryByCode = buildCategoryLookup(databaseState?.ageGroups);
	const athleteByKey = new Map();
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
	const rawAthlete = entry.athlete && typeof entry.athlete === 'object' ? entry.athlete : dbAthlete;
	const athleteForRules = rawAthlete
		? { ...dbAthlete, ...rawAthlete }
		: entry;

	const participations = Array.isArray(athleteForRules?.participations) ? athleteForRules.participations : [];
	const catCode = athleteForRules?.categoryCode || entry.categoryCode || null;
	const mainParticipation = participations.find((p) => catCode && p?.categoryCode === catCode) || participations[0] || null;
	const category = (catCode && rankContext.categoryByCode.get(catCode)) || null;

	const rawSnatch = entry.rawSnatchRank ?? mainParticipation?.snatchRank ?? rawAthlete?.snatchRank;
	const rawCleanJerk = entry.rawCleanJerkRank ?? mainParticipation?.cleanJerkRank ?? rawAthlete?.cleanJerkRank;
	const rawTotal = entry.rawTotalRank ?? mainParticipation?.totalRank ?? rawAthlete?.totalRank;
	const rawMedal = entry.rawMedalRank ?? mainParticipation?.categoryScoreRank ?? mainParticipation?.totalRank ?? rawAthlete?.totalRank;

	const common = {
		athlete: athleteForRules,
		category,
		database: rankContext.database,
		labels: rankContext.rankLabels,
		inProgress: '-'
	};

	const localized = { ...entry };
	if (rawSnatch !== undefined && rawSnatch !== null) {
		localized.snatchRank = formatRankDisplay({ ...common, rank: rawSnatch, rankingType: 'snatch' });
	}
	if (rawCleanJerk !== undefined && rawCleanJerk !== null) {
		localized.cleanJerkRank = formatRankDisplay({ ...common, rank: rawCleanJerk, rankingType: 'cleanJerk' });
	}
	if (rawTotal !== undefined && rawTotal !== null) {
		localized.totalRank = formatRankDisplay({ ...common, rank: rawTotal, rankingType: 'total' });
	}
	if (rawMedal !== undefined && rawMedal !== null) {
		localized.medalRank = formatRankDisplay({ ...common, rank: rawMedal, rankingType: 'medal' });
	}
	return localized;
}

/**
 * Process athletes with flags and normalized attempt arrays
 */
function processAthletes(entries, rankContext = null) {
	return entries.map(entry => {
		if (!entry || entry.isSpacer) return { isSpacer: true };
		
		const classname = entry.classname || '';
		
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
		
		// Strip to display fields only for cloud efficiency
		return stripToDisplayFields(withFlags);
	});
}

/**
 * Sort athletes by rank (for rankings scoreboard)
 */
function sortByRank(athletes) {
	// Filter out spacers for sorting
	const athletesOnly = athletes.filter(a => !a.isSpacer);
	
	// Determine phase: has C&J started?
	const cjStarted = athletesOnly.some(a => a.bestCleanJerk && a.bestCleanJerk !== '-');
	
	// Sort by category, then by rank
	const sorted = [...athletesOnly].sort((a, b) => {
		const catA = a.category || '';
		const catB = b.category || '';
		if (catA !== catB) {
			return catA.localeCompare(catB);
		}

		const rankFieldFor = (athlete) => {
			if (!cjStarted) return 'snatchRank';
			if (athlete.medalRank !== undefined && athlete.medalRank !== null && athlete.medalRank !== '') {
				return 'medalRank';
			}
			return 'totalRank';
		};
		const rankAField = rankFieldFor(a);
		const rankBField = rankFieldFor(b);
		const parsedA = parseInt(a[rankAField], 10);
		const parsedB = parseInt(b[rankBField], 10);
		const rankA = Number.isFinite(parsedA) && parsedA > 0 ? parsedA : Infinity;
		const rankB = Number.isFinite(parsedB) && parsedB > 0 ? parsedB : Infinity;
		return rankA - rankB;
	});
	
	// Insert spacers between categories
	const categories = [...new Set(athletesOnly.map(a => a.category).filter(Boolean))];
	if (categories.length > 1) {
		const result = [];
		let lastCategory = '';
		
		sorted.forEach(athlete => {
			if (athlete.category && athlete.category !== lastCategory) {
				result.push({ isSpacer: true });
			}
			result.push({
				...athlete,
				displayRank: cjStarted
					? (athlete.medalRank !== undefined && athlete.medalRank !== null && athlete.medalRank !== ''
						? (athlete.medalRank !== '-' ? athlete.medalRank : '-')
						: (athlete.totalRank !== '-' ? athlete.totalRank : '-'))
					: (athlete.snatchRank !== '-' ? athlete.snatchRank : '-')
			});
			lastCategory = athlete.category;
		});
		
		return result;
	}
	
	// Single category - just add displayRank
	return sorted.map(athlete => ({
		...athlete,
		displayRank: cjStarted
			? (athlete.medalRank !== undefined && athlete.medalRank !== null && athlete.medalRank !== ''
				? (athlete.medalRank !== '-' ? athlete.medalRank : '-')
				: (athlete.totalRank !== '-' ? athlete.totalRank : '-'))
			: (athlete.snatchRank !== '-' ? athlete.snatchRank : '-')
	}));
}

/**
 * Extract leaders from fopUpdate
 */
function extractLeaders(fopUpdate, rankContext = null) {
	if (!fopUpdate?.leaders || !Array.isArray(fopUpdate.leaders)) return [];
	
	return fopUpdate.leaders
		.map(leader => {
			if (!leader) return null;
			if (leader.isSpacer) return { isSpacer: true };
			
			// V2 format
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
		})
		.filter(Boolean);
}

/**
 * Calculate grid layout (rows for athletes and leaders)
 * 
 * IMPORTANT: This must count exactly the number of rows rendered by AthletesGrid.svelte:
 * - resultRows: one row per entry in athletes array (including spacers)
 * - leaderRows: 1 (title row) + one row per entry in leaders array (including spacers)
 * 
 * The template structure is:
 *   repeat(resultRows, minmax(10px, auto)) 1fr repeat(leaderRows, minmax(10px, auto))
 * Where the 1fr corresponds to the .leaders-spacer div that pushes leaders to bottom.
 */
function calculateGridLayout(athletes, leaders) {
	// Count all athlete entries (including spacers) - one row per entry
	const resultRows = athletes.length;
	
	// Count leader rows: 1 title row + all leader entries (including spacers)
	let leaderRows = 0;
	if (leaders && leaders.length > 0) {
		leaderRows = 1 + leaders.length;  // Title row + each leader/spacer entry
	}
	
	const gridTemplateRows = leaders && leaders.length > 0
		? `repeat(${resultRows}, minmax(10px, auto)) 1fr repeat(${leaderRows}, minmax(10px, auto))`
		: `repeat(${resultRows}, minmax(10px, auto))`;
	
	return { resultRows, leaderRows, gridTemplateRows };
}

/**
 * Get competition statistics
 */
export function getCompetitionStats(databaseState) {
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
	const categories = [...new Set(athletes.map(a => a.categoryName || a.category).filter(Boolean))];
	const teams = [...new Set(athletes.map(a => a.teamName || a.team).filter(Boolean))];

	return {
		totalAthletes: athletes.length,
		activeAthletes: athletes.filter(a => a.total > 0 || a.bestSnatch > 0 || a.bestCleanJerk > 0).length,
		completedAthletes: athletes.filter(a => a.total > 0).length,
		categories,
		teams,
		averageTotal: athletes.filter(a => a.total > 0).reduce((sum, a, _, arr) => sum + a.total / arr.length, 0) || 0
	};
}

/**
 * Get top athletes from competition state
 */
export function getTopAthletes(competitionState, limit = 10) {
	if (!competitionState?.athletes || !Array.isArray(competitionState.athletes)) {
		return [];
	}

	return competitionState.athletes
		.filter(athlete => athlete && (athlete.total > 0 || athlete.bestSnatch > 0 || athlete.bestCleanJerk > 0))
		.sort((a, b) => {
			const totalA = a.total || 0;
			const totalB = b.total || 0;
			if (totalA !== totalB) return totalB - totalA;
			
			const sinclairA = a.sinclair || 0;
			const sinclairB = b.sinclair || 0;
			if (sinclairA !== sinclairB) return sinclairB - sinclairA;
			
			const snatchA = a.bestSnatch || 0;
			const snatchB = b.bestSnatch || 0;
			return snatchB - snatchA;
		})
		.slice(0, limit);
}

/**
 * Get team rankings from hub
 */
export function getTeamRankings() {
	return competitionHub.getTeamRankings();
}

/**
 * Get athletes by category
 */
export function getAthletesByCategory(weightClass = null, gender = null) {
	const state = competitionHub.getState();
	if (!state?.athletes) return [];

	return state.athletes.filter(athlete => {
		if (weightClass && athlete.category !== weightClass) return false;
		if (gender && athlete.gender !== gender) return false;
		return true;
	});
}

/**
 * Get lifting order from competition state
 */
export function getLiftingOrder() {
	const state = competitionHub.getState();
	return state?.liftingOrder || [];
}
