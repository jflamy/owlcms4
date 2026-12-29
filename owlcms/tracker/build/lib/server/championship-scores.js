/**
 * The score of an athlete in the scoring system of a championship, computed as OWLCMS does.
 * scoring-tables.json comes from OWLCMS: see scripts/scoring-tables.js.
 */
import { logger } from '@owlcms/tracker-core';
import { calculateGamx, calculateQPoints, calculateSinclair, calculateSinclairMasters, computeGamxCJ, computeGamxSnatch, Variant } from '@owlcms/tracker-core/scoring';
import TABLES from './scoring-tables.json' with { type: 'json' };

const ROBI_EXPONENT = 3.321928095;

const clamp = (value, low, high) => Math.min(Math.max(value, low), high);

/** the category, given as [maximum weight, ...], that a body weight is in */
const categoryOf = (categories, bodyWeight) => categories?.find(([maximum]) => bodyWeight <= maximum);

/** Q-Youth. As in OWLCMS, there is no coefficient over 20 years or 115 kg. */
function qYouth(total, bodyWeight, gender, age) {
	const coefficient = (weight) => TABLES.ageFactors[gender]?.[weight - 30]?.[Math.max(age, 8) - 8] ?? 1;
	const weight = clamp(bodyWeight, 30, 190);
	const floor = Math.floor(weight);
	return total * (coefficient(floor) + (weight - floor) * (coefficient(Math.ceil(weight)) - coefficient(floor)));
}

function robi(total, bodyWeight, gender, age) {
	const [, record, juniorRecord] = categoryOf(TABLES.robi[age <= 17 ? 'youth' : 'senior'][gender], bodyWeight) ?? [];
	const reference = age > 17 && age <= 20 ? juniorRecord : record;
	return reference > 0 ? 1000 * (total / reference) ** ROBI_EXPONENT : 0;
}

/**
 * The body weight used for the scores by category: the maximum of the senior category that the athlete would be in.
 * The senior categories are those of the SR age group of the competition, or else those of the IWF.
 */
function categoryWeight(databaseState, bodyWeight, gender) {
	const senior = (databaseState?.ageGroups || []).find((ageGroup) => ageGroup?.code === 'SR' && ageGroup.gender === gender);
	const maximums = senior?.categories?.length > 0 ? senior.categories.map((category) => Number(category.maximumWeight)).sort((a, b) => a - b) : TABLES.seniorCategories[gender];
	const [maximum] = categoryOf(maximums?.map((value) => [value]), bodyWeight) ?? [];
	if (!maximum) return 0;
	if (maximum > 900) return gender === 'M' ? 150 : 125;
	return Math.max(maximum, gender === 'M' ? 55 : 45);
}

/**
 * @param {string} system - The name that OWLCMS gives to the scoring system, such as BW_SINCLAIR or QAGE
 * @param {object} athlete - gender (M or F), age, bodyWeight, bestSnatch, bestCleanJerk and total, as numbers
 * @param {object} config
 * @param {object} config.databaseState
 * @param {number} config.sinclairYear
 * @param {number} config.smhfOverrideSinclairYear
 * @param {number} config.smhfAgeFactorYear
 * @param {boolean} [config.withoutTotal] - The championship includes the athletes without a total: their score is that of their best lifts
 * @returns {number} 0 when there is no score
 */
export function championshipScore(system, { gender, age, bodyWeight, bestSnatch, bestCleanJerk, total: madeTotal }, config) {
	if (!(bodyWeight > 0) || !['M', 'F'].includes(gender)) return 0;
	if (!(madeTotal > 0) && !config.withoutTotal) return 0;
	const total = madeTotal > 0 ? madeTotal : bestSnatch + bestCleanJerk;
	const byCategory = () => categoryWeight(config.databaseState, bodyWeight, gender);

	switch (system) {
		case 'BW_SINCLAIR':
		case 'SINCLAIR':
			return calculateSinclair(total, bodyWeight, gender, config.sinclairYear);
		case 'SMM':
		case 'SMHF':
			return calculateSinclairMasters(total, bodyWeight, gender, age, config.smhfOverrideSinclairYear, config.smhfAgeFactorYear);
		case 'Q_POINTS':
		case 'QPOINTS':
			return calculateQPoints(total, bodyWeight, gender, 0);
		case 'Q_MASTERS':
		case 'QMASTERS':
		case 'QAGE':
			return calculateQPoints(total, bodyWeight, gender, age);
		case 'AGEFACTORS':
			return qYouth(total, bodyWeight, gender, age);
		case 'ROBI':
			// in OWLCMS too, this one is always for the total
			return madeTotal > 0 ? robi(madeTotal, bodyWeight, gender, age) : 0;
		case 'GAMX':
			return calculateGamx(gender, bodyWeight, total, Variant.SENIOR, null);
		case 'GAMX_M':
		case 'GAMX_MASTERS':
			return calculateGamx(gender, bodyWeight, total, Variant.MASTERS, age);
		case 'GAMX_A':
			return calculateGamx(gender, bodyWeight, total, Variant.AGE_ADJUSTED, age);
		case 'GAMX_U':
			return calculateGamx(gender, bodyWeight, total, Variant.U17, age);
		case 'GAMX_S':
			return computeGamxSnatch(gender, bodyWeight, bestSnatch, Variant.SENIOR, null);
		case 'GAMX_C':
			return computeGamxCJ(gender, bodyWeight, bestCleanJerk, Variant.SENIOR, null);
		case 'GAMX_MS':
			return computeGamxSnatch(gender, bodyWeight, bestSnatch, Variant.MASTERS, age);
		case 'GAMX_MC':
			return computeGamxCJ(gender, bodyWeight, bestCleanJerk, Variant.MASTERS, age);
		case 'CAT_SINCLAIR':
			return calculateSinclair(total, byCategory(), gender, config.sinclairYear);
		case 'CAT_QPOINTS':
			return calculateQPoints(total, Math.round(byCategory()), gender, 0);
		case 'CAT_GAMX':
			return calculateGamx(gender, byCategory(), total, Variant.SENIOR, null);
		case 'TOTAL':
			return total;
		default:
			// not the total: it would look like a score
			logger.warn(`[Championship scores] Unknown scoring system: ${system}`);
			return 0;
	}
}
