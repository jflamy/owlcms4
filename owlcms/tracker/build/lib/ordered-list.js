export function parseOrderedList(value) {
	const parsed = JSON.parse(value);
	if (!Array.isArray(parsed) || !parsed.every((item) => typeof item === 'string' && item !== '')) {
		throw new Error('Expected a JSON array of nonempty strings.');
	}
	return parsed;
}

export function moveOrderedItem(items, index, offset) {
	const target = index + offset;
	if (index < 0 || index >= items.length || target < 0 || target >= items.length) return items;
	const result = [...items];
	[result[index], result[target]] = [result[target], result[index]];
	return result;
}
