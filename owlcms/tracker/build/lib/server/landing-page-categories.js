import { existsSync, readFileSync } from 'fs';
import { join } from 'path';
import { logger } from '@owlcms/tracker-core';
import { pluginsFolder } from './folders.js';

const defaultTitleByCategory = new Map([
	['standard', 'Standard Scoreboards'],
	['jury', 'Jury'],
	['team', 'Team Scoreboards'],
	['attempt-information', 'Attempt Information'],
	['documents', 'Documents'],
	['remote-control', 'Remote Control'],
	['video', 'Video'],
	['checkpoints', 'Checkpoints']
]);

// owlcms has its own scoreboards: what it does not have comes first
const BUILT_IN_CATEGORIES = [
	'documents', 'video', 'jury', 'team', 'standard', 'attempt-information', 'checkpoints', 'remote-control'
];

// for the scoreboards. The jury and the checkpoints are not listed: they belong on the computer of the competition
const SEPARATE_CATEGORIES = ['standard', 'team', 'attempt-information', 'documents', 'video', 'remote-control'];

/** whether this tracker was started with owlcms, by the control panel */
export function isBuiltInTracker() {
	return process.env.TRACKER_BUILTIN === 'true';
}

function defaultCategories() {
	return (isBuiltInTracker() ? BUILT_IN_CATEGORIES : SEPARATE_CATEGORIES)
		.map((category) => ({ category, title: getDefaultTitle(category) }));
}

let cachedConfiguredLandingPageCategories = null;

function cloneCategories(categories) {
	return categories.map((section) => ({ ...section }));
}

function titleCaseCategory(category) {
	return String(category || '')
		.split(/[-_]+/)
		.filter(Boolean)
		.map((part) => part.charAt(0).toUpperCase() + part.slice(1))
		.join(' ');
}

function getDefaultTitle(category) {
	return defaultTitleByCategory.get(category) || titleCaseCategory(category);
}

function toBooleanFlag(value) {
	return value === true;
}

function normalizeLandingPageCategories(rawConfig) {
	const rawCategories = Array.isArray(rawConfig?.categories)
		? rawConfig.categories
		: null;

	if (!rawCategories) {
		return [];
	}

	const seenCategories = new Set();
	const normalized = [];

	for (const entry of rawCategories) {
		let category = '';
		let title = '';
		let hidden = false;

		if (typeof entry === 'string') {
			category = entry.trim();
		} else if (entry && typeof entry === 'object') {
			category = String(entry.category || '').trim();
			title = String(entry.title || '').trim();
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
		const category = String(scoreboard?.category || '').trim();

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
	return categories
		.filter((section) => section?.hidden !== true)
		.map(({ hidden, ...section }) => ({ ...section }));
}

/** the sections chosen by the user in plugins/categories.json, or the default ones */
function loadLandingPageCategoriesFromDisk() {
	const filePath = join(pluginsFolder(), 'categories.json');
	if (existsSync(filePath)) {
		try {
			const normalized = normalizeLandingPageCategories(JSON.parse(readFileSync(filePath, 'utf8')));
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

export function loadLandingPageCategories(scoreboards = []) {
	if (!cachedConfiguredLandingPageCategories) {
		cachedConfiguredLandingPageCategories = loadLandingPageCategoriesFromDisk();
	}

	return getVisibleCategories(appendExtraCategories(cachedConfiguredLandingPageCategories, scoreboards));
}