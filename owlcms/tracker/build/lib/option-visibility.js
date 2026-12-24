export function isOptionVisible(option, values) {
	if (!option.visibleWhen) return true;
	return Object.entries(option.visibleWhen).every(([key, expected]) => values?.[key] === expected);
}
