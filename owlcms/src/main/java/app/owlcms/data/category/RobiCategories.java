/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.category;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.commons.lang3.ObjectUtils;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.slf4j.LoggerFactory;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.Gender;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.ResourceWalker;
import ch.qos.logback.classic.Logger;

/**
 * This class is used to compute the Robi score for athletes based on their body weight. It locates what the athlete's category if the Athlete was competing in
 * a IWF competition.
 */
public class RobiCategories {

	@SuppressWarnings("unused")
	private class RobiComparator implements Comparator<Category> {

		@Override
		public int compare(Category c1, Category c2) {
			try {
				// because we are getting c2 as the fake value being searched, we invert the
				// return value of comparison.

				if (c2.getGender() != c1.getGender()) {
					int compare = ObjectUtils.compare(c2, c1);
					// logger.trace(dumpCat(c2) + " " + compare + " " + dumpCat(c1));
					return -compare;
				}
				// c2 is a fake category where the upper and lower bounds are the athlete's
				// weight
				if (c2.getMinimumWeight() >= c1.getMinimumWeight() && c2.getMaximumWeight() <= c1.getMaximumWeight()) {
					// logger.trace(dumpCat(c2)+" == "+dumpCat(c1));
					return 0;
				} else if (c2.getMinimumWeight() > c1.getMaximumWeight()) {
					// logger.trace(dumpCat(c2)+" > "+dumpCat(c1));
					return -1;
				} else {
					// logger.trace(dumpCat(c2)+" < "+dumpCat(c1));
					return 1;
				}
			} catch (Exception e) {

			}
			return 0;
		}
	}

	public static final String ROBI_CATEGORIES_XLSX = "/robi/RobiCategories.xlsx";
	static Logger logger = (Logger) LoggerFactory.getLogger(RobiCategories.class);
	private static ArrayList<Category> jrSrReferenceCategories = null;
	private static ArrayList<Category> ythReferenceCategories;

	/**
	 * Create ROBI reference categories from a standard IWF records workbook.
	 *
	 * @param workbook
	 * @return
	 */
	public static Map<String, Category> createCategoryTemplates(Workbook workbook) {
		Map<String, Category> categoryMap = new HashMap<>();
		DataFormatter dataFormatter = new DataFormatter();

		for (Sheet sheet : workbook) {
			Row headerRow = sheet.getRow(0);
			if (headerRow == null) {
				continue;
			}
			Map<String, Integer> columns = headerColumns(headerRow, dataFormatter);
			if (!columns.keySet().containsAll(
			        List.of("Federation", "RecordName", "AgeGroup", "M/F", "bwLow", "bwUpper", "Lift", "Record"))) {
				continue;
			}

			for (int rowNumber = 1; rowNumber <= sheet.getLastRowNum(); rowNumber++) {
				Row row = sheet.getRow(rowNumber);
				if (row == null || !cellValue(row, columns, "Federation", dataFormatter).equals("IWF")
				        || !cellValue(row, columns, "RecordName", dataFormatter).equals("World")
				        || !cellValue(row, columns, "Lift", dataFormatter).equals("Total")) {
					continue;
				}

				String ageGroup = cellValue(row, columns, "AgeGroup", dataFormatter);
				String genderCode = cellValue(row, columns, "M/F", dataFormatter);
				if (!List.of("SR", "JR", "Youth").contains(ageGroup)
				        || !List.of("M", "F").contains(genderCode)) {
					continue;
				}

				Cell upperCell = row.getCell(columns.get("bwUpper"));
				Cell recordCell = row.getCell(columns.get("Record"));
				Cell lowerCell = row.getCell(columns.get("bwLow"));
				try {
					String upperText = dataFormatter.formatCellValue(upperCell).trim();
					double minimumWeight = Double.parseDouble(dataFormatter.formatCellValue(lowerCell).trim());
					double maximumWeight = upperText.startsWith(">") ? 999.0D
					        : Double.parseDouble(upperText);
					int record = (int) Math.round(Double.parseDouble(dataFormatter.formatCellValue(recordCell).trim()));
					Gender gender = Gender.valueOf(genderCode);
					String categoryGroup = ageGroup.equals("Youth") ? "Youth" : "JR-SR";
					String key = categoryGroup + "|" + gender + "|" + maximumWeight;
					Category category = categoryMap.computeIfAbsent(key, ignored -> {
						Category newCategory = new Category();
						newCategory.setGender(gender);
						newCategory.setMinimumWeight(minimumWeight);
						newCategory.setMaximumWeight(maximumWeight);
						newCategory.setWrSr(0);
						newCategory.setWrJr(0);
						newCategory.setWrYth(0);
						return newCategory;
					});
					switch (ageGroup) {
						case "SR" -> category.setWrSr(record);
						case "JR" -> category.setWrJr(record);
						case "Youth" -> category.setWrYth(record);
						default -> throw new IllegalStateException("Unexpected age group " + ageGroup);
					}
				} catch (RuntimeException e) {
					Cell location = upperCell != null ? upperCell : row.getCell(0);
					String address = location != null ? location.getAddress().toString()
					        : "row " + (rowNumber + 1);
					logger.error("Error processing record at {}: {}", address, LoggerUtils.stackTrace(e));
					throw new IllegalArgumentException("Error processing IWF record at "
					        + sheet.getSheetName() + "!" + address, e);
				}
			}
		}
		if (categoryMap.isEmpty()) {
			throw new IllegalArgumentException("No IWF total world records found in ROBI workbook");
		}
		return categoryMap;
	}

	private static String cellValue(Row row, Map<String, Integer> columns, String name, DataFormatter dataFormatter) {
		Cell cell = row.getCell(columns.get(name));
		return cell == null ? "" : dataFormatter.formatCellValue(cell).trim();
	}

	private static Map<String, Integer> headerColumns(Row headerRow, DataFormatter dataFormatter) {
		Map<String, Integer> columns = new HashMap<>();
		for (Cell cell : headerRow) {
			columns.put(dataFormatter.formatCellValue(cell).trim(), cell.getColumnIndex());
		}
		return columns;
	}

	public static Category findRobiCategory(Athlete a) {
		return findIWFCategory(a, false);
	}

	public static Category findIWFCategory(Athlete a, boolean forceJrSr) {
		if (a.getBodyWeight() == null || a.getBodyWeight() < 0.1) {
			return null;
		}
		if (jrSrReferenceCategories == null) {
			loadJrSrReferenceCategories();
		}
		if (ythReferenceCategories == null) {
			loadYthReferenceCategories();
		}
		// RobiCategories x = new RobiCategories();
		List<Category> categories;
		Integer age = a.getAge();
		if (!forceJrSr && (age != null && age <= 17)) {
			categories = ythReferenceCategories;
		} else {
			categories = jrSrReferenceCategories;
		}

		return categories.stream().filter(iwfCategory -> iwfCategory.getGender().equals(a.getGender())
		        && a.getBodyWeight() > iwfCategory.minimumWeight && a.getBodyWeight() <= iwfCategory.maximumWeight)
		        .findFirst().orElse(null);
	}

	@SuppressWarnings("unused")
	private static String dumpCat(Category c) {
		StringBuilder sb = new StringBuilder();
		sb.append("code=");
		sb.append(c.getComputedCode());
		sb.append(" gender=");
		sb.append(c.getGender());
		sb.append(" min=");
		sb.append(c.getMinimumWeight());
		sb.append(" max=");
		sb.append(c.getMaximumWeight());
		return sb.toString();
	}

	private static void loadJrSrReferenceCategories() {
		String localizedName = ROBI_CATEGORIES_XLSX;
		InputStream localizedResourceAsStream;
		try {
			localizedResourceAsStream = ResourceWalker.getResourceAsStream(localizedName);
			try (Workbook workbook = WorkbookFactory.create(localizedResourceAsStream)) {
				Map<String, Category> referenceCategoryMap = createCategoryTemplates(workbook);
				// get the IWF categories, sorted.
				jrSrReferenceCategories = referenceCategoryMap.values()
				        .stream()
				        .filter(c -> c.getWrSr() > 0)
				        .sorted()
				        // .peek(c -> {logger.trace(c.getCode());})
				        .collect(Collectors.toCollection(ArrayList::new));
				workbook.close();
			} catch (Exception e) {
				logger.error("could not process ageGroup configuration\n{}", LoggerUtils./**/stackTrace(e));
			}
			Double prevMax = 0.0D;
			// int i = 0;
			for (Category refCat : jrSrReferenceCategories) {
				refCat.setMinimumWeight(prevMax);
				// logger.trace(i + " " + dumpCat(referenceCategories.get(i)));
				prevMax = refCat.getMaximumWeight();
				if (prevMax >= 998.00D) {
					prevMax = 0.0D;
				}
				// i++;
			}
		} catch (FileNotFoundException e1) {
			logger.error("could not read ageGroup configuration\n{}", LoggerUtils./**/stackTrace(e1));
		}

	}

	private static void loadYthReferenceCategories() {
		String localizedName = ROBI_CATEGORIES_XLSX;
		InputStream localizedResourceAsStream;
		try {
			localizedResourceAsStream = ResourceWalker.getResourceAsStream(localizedName);
			try (Workbook workbook = WorkbookFactory.create(localizedResourceAsStream)) {
				Map<String, Category> referenceCategoryMap = createCategoryTemplates(workbook);
				// get the IWF categories, sorted.
				ythReferenceCategories = referenceCategoryMap.values()
				        .stream()
				        .filter(c -> c.getWrYth() > 0)
				        .sorted()
				        // .peek(c -> {logger.trace(c.getCode());})
				        .collect(Collectors.toCollection(ArrayList::new));
				workbook.close();
			} catch (Exception e) {
				logger.error("could not process ageGroup configuration\n{}", LoggerUtils./**/stackTrace(e));
			}
			Double prevMax = 0.0D;
			// int i = 0;
			for (Category refCat : ythReferenceCategories) {
				refCat.setMinimumWeight(prevMax);
				// logger.trace(i + " " + dumpCat(ythReferenceCategories.get(i)));
				prevMax = refCat.getMaximumWeight();
				if (prevMax >= 998.00D) {
					prevMax = 0.0D;
				}
				// i++;
			}
		} catch (FileNotFoundException e1) {
			logger.error("could not find ageGroup configuration\n{}", LoggerUtils./**/stackTrace(e1));
		}

	}
}
