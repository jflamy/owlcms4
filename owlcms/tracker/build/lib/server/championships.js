/** The names of the championships that have an active age group, in the order of the age groups */
export function activeChampionshipNames(databaseState) {
	return [...new Set((databaseState?.ageGroups || []).filter((ageGroup) => ageGroup?.active && ageGroup.championshipName).map((ageGroup) => ageGroup.championshipName))];
}
