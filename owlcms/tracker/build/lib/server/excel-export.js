/** The Excel files that the plug-ins produce from their settings dialog. A plug-in that uses this has `additionalDependencies: ['exceljs']`. */
import { logger } from '@owlcms/tracker-core';
import { parseFormattedNumber } from '@owlcms/tracker-core/utils';

const HEADER_FILL = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF4472C4' } };
/** A font without a name is not the same as that of the other cells */
const font = (style) => ({ name: 'Calibri', size: 11, ...style });
const HEADER_FONT = font({ bold: true, color: { argb: 'FFFFFFFF' } });
const TEAM_FILL = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFE7E6E6' } };
const COUNTED_FILL = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFFFF2CC' } };
const BORDER = { top: { style: 'thin' }, bottom: { style: 'thin' }, left: { style: 'thin' }, right: { style: 'thin' } };

/** Excel refuses some characters in the name of a sheet, and names over 31 characters */
export const sheetName = (text) => text.replace(/[*?:\\/[\]]/g, ' ').slice(0, 31);

/** A number that Excel can add and sort; empty when the scoreboard shows a dash */
export const numberCell = (value) => parseFormattedNumber(value) || '';

/** Whole numbers are numbers for Excel too, which warns about those that are text; anything else, such as a dash, is as shown */
const wholeNumberOrText = (value) => (/^\d+$/.test(value ?? '') ? Number(value) : value);

function styleHeader(cell) {
	cell.fill = HEADER_FILL;
	cell.font = HEADER_FONT;
	cell.alignment = { vertical: 'middle', horizontal: 'center' };
	cell.border = BORDER;
}

/**
 * The result of an action that downloads an Excel file.
 * @param {string} name - Start of the name of the file; the date is added
 * @param {(workbook: object) => void} fill - Adds the sheets to the workbook
 */
export async function excelFile(name, fill) {
	let ExcelJS;
	try {
		// Not in the bundle; there may be a default export or not
		const module = await import('exceljs');
		ExcelJS = module.default || module;
	} catch {
		return { success: false, error: 'missing_dependency', message: 'ExcelJS is not installed. Run: npm install exceljs' };
	}

	try {
		const workbook = new ExcelJS.Workbook();
		workbook.creator = 'OWLCMS Tracker';
		workbook.created = new Date();
		fill(workbook);
		const buffer = await workbook.xlsx.writeBuffer();
		return {
			success: true,
			binary: true,
			contentType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
			filename: `${name}_${new Date().toISOString().slice(0, 10)}.xlsx`,
			buffer: buffer.toString('base64')
		};
	} catch (error) {
		logger.error(`[${name}] Excel export error:`, error.message);
		return { success: false, error: 'export_failed', message: error.message };
	}
}

/**
 * Tables of teams, one under the other: the rank, the team, then the other columns.
 * @param {object} worksheet
 * @param {Array<{title?: string, headers: string[], rows: Array<Array<string|number>>, formats?: string[]}>} tables - `formats` are the number formats of the columns
 */
export function writeTeamTables(worksheet, tables) {
	const columnCount = Math.max(...tables.map((table) => table.headers.length));
	for (let col = 1; col <= columnCount; col++) worksheet.getColumn(col).width = col === 1 ? 8 : col === 2 ? 32 : 18;

	for (const { title, headers, rows, formats = [] } of tables) {
		if (title) worksheet.addRow([title]).font = font({ bold: true, size: 14 });
		worksheet.addRow(headers).eachCell((cell) => {
			styleHeader(cell);
		});
		for (const values of rows) {
			const row = worksheet.addRow(values);
			headers.forEach((_, index) => {
				const cell = row.getCell(index + 1);
				cell.border = BORDER;
				if (index === 0) cell.alignment = { horizontal: 'center' };
				if (formats[index]) cell.numFmt = formats[index];
			});
		}
		worksheet.addRow([]);
	}
}

/**
 * What the two sheets with athletes show.
 *
 * @typedef {object} TeamSection - The women's teams, the men's teams or the mixed teams, of a championship if there are several
 * @property {string|null} title
 * @property {string} format - The number format of the scores
 * @property {Array<{teamName: string, scores: Record<string, number>, athletes: object[]}>} teams - The athletes are those of the
 *   team scoreboard, with `scores` and `includedInTeamScore`
 *
 * @typedef {{key: string, header: string}} ScoreColumn - A column with the value that `scores` has for the key. The last one has the
 *   score that ranks the teams.
 */

/** The columns that both sheets have, each with how to fill its cell for an athlete */
function athleteColumns(headers, scoreColumns) {
	const number = (header, width, value, style) => ({ header, width, style, right: true, value: (athlete) => numberCell(value(athlete)) });
	const attempts = (prefix, field) => [0, 1, 2].map((index) => ({
		header: `${prefix}${index + 1}`,
		width: 8,
		right: true,
		value: (athlete) => {
			const text = athlete[field]?.[index]?.stringValue;
			return text && text !== '\u00A0' ? wholeNumberOrText(text) : null;
		},
		style: (cell, athlete) => {
			if (cell.value && athlete[field][index].liftStatus === 'bad') cell.font = font({ strike: true, color: { argb: 'FFFF0000' } });
		}
	}));
	const bold = (cell) => { cell.font = font({ bold: true }); };

	return {
		membership: { header: headers.membership, width: 14, value: (athlete) => athlete.membership },
		name: { header: headers.name, width: 40, value: (athlete) => athlete.fullName || '' },
		category: { header: headers.category, width: 10, value: (athlete) => athlete.category || '' },
		bodyWeight: number(headers.bodyWeight, 10, (athlete) => athlete.bodyWeight, (cell) => { cell.numFmt = '0.00'; }),
		birth: { header: headers.birth, width: 8, value: (athlete) => wholeNumberOrText(athlete.yearOfBirth) || '' },
		team: { header: headers.team, width: 20, value: (athlete) => athlete.teamName || '' },
		snatch: [...attempts('Sn', 'sattempts'), number(headers.best, 10, (athlete) => athlete.bestSnatch, bold)],
		cleanJerk: [...attempts('CJ', 'cattempts'), number(headers.best, 10, (athlete) => athlete.bestCleanJerk, bold)],
		total: number(headers.total, 10, (athlete) => athlete.displayTotal, bold),
		scores: scoreColumns.map(({ key, header }, index) => ({
			...number(header, scoreColumns.length > 1 ? 20 : 12, (athlete) => athlete.scores[key]),
			style: (cell, athlete, format) => {
				cell.numFmt = format;
				// the score that counts for the team
				if (athlete.includedInTeamScore && index === scoreColumns.length - 1) {
					cell.fill = COUNTED_FILL;
					bold(cell);
				}
			}
		}))
	};
}

function writeAthleteRow(row, columns, athlete, format) {
	columns.forEach((column, index) => {
		const cell = row.getCell(index + 1);
		cell.value = column.value(athlete);
		if (column.right) cell.alignment = { horizontal: 'right' };
		column.style?.(cell, athlete, format);
		cell.border = BORDER;
	});
}

/**
 * The athletes grouped by team, one section after the other; a section with a title starts with it
 * @param {TeamSection[]} sections
 * @param {ScoreColumn[]} scoreColumns
 */
export function writeGroupedSheet(worksheet, sections, headers, scoreColumns) {
	const { membership, name, category, bodyWeight, birth, team, snatch, cleanJerk, total, scores } = athleteColumns(headers, scoreColumns);
	const columns = [membership, name, category, bodyWeight, birth, team, ...snatch, ...cleanJerk, total, ...scores];
	columns.forEach((column, index) => { worksheet.getColumn(index + 1).width = column.width; });

	// Two rows of headings: the snatch and the clean & jerk are over their attempts, and the others take both rows
	const lifts = [[headers.snatch, snatch], [headers.cleanJerk, cleanJerk]];
	columns.forEach((column, index) => {
		const col = index + 1;
		const [liftHeader, lift] = lifts.find(([, liftColumns]) => liftColumns.includes(column)) ?? [];
		if (!lift) {
			worksheet.mergeCells(1, col, 2, col);
			worksheet.getCell(1, col).value = column.header;
		} else {
			const place = lift.indexOf(column);
			if (place === 0) {
				worksheet.mergeCells(1, col, 1, col + lift.length - 1);
				worksheet.getCell(1, col).value = liftHeader;
			}
			worksheet.getCell(2, col).value = place < 3 ? place + 1 : column.header;
		}
		styleHeader(worksheet.getCell(1, col));
		styleHeader(worksheet.getCell(2, col));
	});

	let currentRow = 3;
	for (const { title, format, teams } of sections) {
		if (title) {
			worksheet.mergeCells(currentRow, 1, currentRow, columns.length);
			const cell = worksheet.getCell(currentRow++, 1);
			cell.value = title;
			cell.font = font({ bold: true, size: 14 });
		}

		for (const { teamName, scores: teamScores, athletes } of teams) {
			if (athletes.length === 0) continue;

			const teamRow = worksheet.getRow(currentRow);
			worksheet.mergeCells(currentRow++, 1, currentRow - 1, 6);
			columns.forEach((_, index) => { teamRow.getCell(index + 1).border = BORDER; });
			const heading = (cell, value, horizontal) => {
				cell.value = value;
				cell.font = font({ bold: true, size: 12 });
				cell.fill = TEAM_FILL;
				cell.alignment = { vertical: 'middle', horizontal };
			};
			heading(teamRow.getCell(1), teamName, 'left');
			scoreColumns.forEach(({ key }, index) => {
				const cell = teamRow.getCell(columns.length - scoreColumns.length + index + 1);
				heading(cell, teamScores[key] ?? '', 'right');
				cell.numFmt = format;
			});

			for (const athlete of athletes) writeAthleteRow(worksheet.getRow(currentRow++), columns, athlete, format);
			currentRow++;
		}
	}
}

/**
 * One row per athlete, in the order given
 * @param {Array<{title: string|null, format: string, athlete: object}>} rows - `title` is that of the section
 * @param {ScoreColumn[]} scoreColumns
 * @param {{sectionHeader?: string, genderHeader: string}} options - With a sectionHeader, the first column has the title of the section
 */
export function writeAthleteSheet(worksheet, rows, headers, scoreColumns, { sectionHeader, genderHeader }) {
	const { membership, name, category, bodyWeight, birth, team, snatch, cleanJerk, total, scores } = athleteColumns(headers, scoreColumns);
	const columns = [
		membership, team, name, category, bodyWeight, birth, ...snatch, ...cleanJerk, total, ...scores,
		// only for the athletes who count for their team
		{ header: genderHeader, width: 8, value: (athlete) => (athlete.includedInTeamScore ? athlete.gender : null), style: (cell) => { cell.alignment = { horizontal: 'center' }; } }
	];
	if (sectionHeader) columns.unshift({ header: sectionHeader, width: 20, value: (athlete) => athlete.sectionTitle });

	columns.forEach((column, index) => {
		worksheet.getColumn(index + 1).width = column.width;
		const cell = worksheet.getCell(1, index + 1);
		cell.value = column.header;
		styleHeader(cell);
	});
	rows.forEach(({ title, format, athlete }, index) => writeAthleteRow(worksheet.getRow(index + 2), columns, { ...athlete, sectionTitle: title }, format));
}
