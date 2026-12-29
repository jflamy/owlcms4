/**
 * The IMWA rules for the team points of the Masters, as OWLCMS applies them:
 * only the total gives points, and there are fewer points in the categories with one or two athletes.
 */

// OWLCMS only counts the athletes of the age groups that start at this age
const MASTERS_MINIMUM_AGE = 30;

const appliesImwa = ({ competition, config } = {}) => competition?.imwa === true
	// the IWF rules replace those of IMWA
	&& !String(config?.featureSwitches ?? '').split(/[,;\s]+/).some((name) => name.toLowerCase() === 'tcrrcompliance');

/** The number of athletes who weighed in, for each Masters category */
function countAthletes({ ageGroups = [], athletes = [] }) {
	const counts = new Map(ageGroups
		.filter((ageGroup) => ageGroup?.minAge >= MASTERS_MINIMUM_AGE)
		.flatMap((ageGroup) => (ageGroup.categories || []).map(({ code }) => [code, 0])));
	for (const athlete of athletes) {
		if (!(Number(athlete?.bodyWeight) > 0.1)) continue;
		for (const { categoryCode } of athlete.participations || []) {
			if (counts.has(categoryCode)) counts.set(categoryCode, counts.get(categoryCode) + 1);
		}
	}
	return counts;
}

/**
 * @param {object} databaseState
 * @returns {{ applies: function, places: function }}
 *   applies(championship, athlete): whether the IMWA rules are used for this athlete: the championship or the session is for Masters
 *   places(categoryCode, [first, second, third]): the points for the first three places of the category
 */
export function imwaPoints(databaseState) {
	if (!appliesImwa(databaseState)) return { applies: () => false, places: (_categoryCode, points) => points };

	const mastersSessions = new Set((databaseState.sessions || []).filter((session) => session?.masters === true).map(({ name }) => String(name)));
	const counts = countAthletes(databaseState);
	return {
		applies: (championship, athlete) => championship?.type === 'MASTERS' || mastersSessions.has(String(athlete?.sessionName)),
		places: (categoryCode, [first, second, third]) => {
			const count = counts.get(categoryCode);
			if (count === 1) return [third, 0, 0];
			if (count === 2) return [second, third, 0];
			return [first, second, third];
		}
	};
}
