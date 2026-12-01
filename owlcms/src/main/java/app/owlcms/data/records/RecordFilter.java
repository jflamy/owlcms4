/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.records;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.slf4j.LoggerFactory;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;

import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.BaseJsonNode;
import tools.jackson.databind.node.ObjectNode;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.i18n.Translator;
import app.owlcms.utils.JsonUtils;
import ch.qos.logback.classic.Logger;

public class RecordFilter {

	@SuppressWarnings("unused")
	private static Logger logger = (Logger) LoggerFactory.getLogger(RecordFilter.class);
	private static Boolean recordNameIsCategory = null;

	public static BaseJsonNode buildRecordJson(List<RecordEvent> displayedRecords, Set<RecordEvent> challengedRecords,
	        Integer snatchRequest, Integer cjRequest,
	        Integer totalRequest,
	        Athlete a) {

		if (recordNameIsCategory == null) {
			recordNameIsCategory = FeatureSwitch.RECORD_NAME_IS_CATEGORY.isEffective();
			logger.debug("setting recordNameIsCategory {}", recordNameIsCategory);
		}

		Integer bestSnatch = null;
		Integer bestCleanJerk = null;
		Integer bestTotal = null;
		List<RecordEvent> personalEvents = RecordRepository.findPersonalRecords(PersonalRecords.identityFor(a));
		for (RecordEvent personal : personalEvents) {
			if (personal.getRecordValue() == null) {
				continue;
			}
			int value = (int) Math.round(personal.getRecordValue());
			if (personal.getRecordLift() == Ranking.SNATCH && (bestSnatch == null || value > bestSnatch)) {
				bestSnatch = value;
			} else if (personal.getRecordLift() == Ranking.CLEANJERK
			        && (bestCleanJerk == null || value > bestCleanJerk)) {
				bestCleanJerk = value;
			} else if (personal.getRecordLift() == Ranking.TOTAL && (bestTotal == null || value > bestTotal)) {
				bestTotal = value;
			}
		}
		boolean personalRecords = bestSnatch != null || bestCleanJerk != null || bestTotal != null;
		if (!personalRecords && (displayedRecords == null || displayedRecords.isEmpty())) {
			return JsonUtils.nullNode();
		}

		Multimap<String, RecordEvent> recordsByAgeWeight = ArrayListMultimap.create();
		TreeMap<String, String> rowOrder = new TreeMap<>();
		for (RecordEvent re : displayedRecords) {
			if (PersonalRecords.isPersonal(re)) {
				continue;
			}
			// rows are ordered according to configuration

			String order = getRowOrder(re.getRecordName(), re.getFileName());

			rowOrder.put(order, re.getRecordName());

			// synthetic key to arrange records in correct box.
			// expected order U13 < U15 < JR < U23 < SR < Open
			// Open is after SR, because is 0-999 -- is less specific than 15-999
			// (smaller min goes after)
			try {
				String key2 = String.format("%d_%03d_%03d_%03d_%s",
				        re.getGender().ordinal(),
				        re.getAgeGrpUpper(), 999 - re.getAgeGrpLower(),
				        re.getBwCatUpper(),
				        // re.getRecordFederation()
				        recordNameIsCategory ? re.getRecordFederation() : "");
				recordsByAgeWeight.put(key2, re);
			} catch (Exception e) {
				logger.error("formatting error {}", e);
			}
		}

		// order columns left to right in ascending age groups;
		List<String> columnOrder = recordsByAgeWeight.keySet().stream().sorted()
		        .collect(Collectors.toList());

		@SuppressWarnings("unchecked")
		List<RecordEvent>[][] recordTable = new ArrayList[rowOrder.size()][columnOrder.size()];
		ArrayList<String> rowRecordNames = new ArrayList<>(rowOrder.values());

		for (int j1 = 0; j1 < columnOrder.size(); j1++) {
			Collection<RecordEvent> recordsForCurrentCategory = recordsByAgeWeight.get(columnOrder.get(j1));
			for (int i1 = 0; i1 < rowOrder.size(); i1++) {
				String curRowRecordName = rowRecordNames.get(i1);

				List<RecordEvent> recordFound = recordsForCurrentCategory.stream()
				        .filter(r -> r.getRecordName().contentEquals(curRowRecordName)).collect(Collectors.toList());

				// put them in snatch/cj/total order (not needed really), then largest record
				// first in case of multiple
				// records
				recordFound.sort(Comparator.comparing(RecordEvent::getRecordLift)
				        .thenComparing(Comparator.comparing(RecordEvent::getRecordValue).reversed()));

				// keep the largest record
				List<RecordEvent> maxRecordFound = new ArrayList<>();
				recordFound.stream().filter(r -> r.getRecordLift() == Ranking.SNATCH).findFirst()
				        .ifPresent(r -> maxRecordFound.add(r));
				recordFound.stream().filter(r -> r.getRecordLift() == Ranking.CLEANJERK).findFirst()
				        .ifPresent(r -> maxRecordFound.add(r));
				recordFound.stream().filter(r -> r.getRecordLift() == Ranking.TOTAL).findFirst()
				        .ifPresent(r -> maxRecordFound.add(r));
				recordTable[i1][j1] = maxRecordFound;
			}
		}

		ObjectNode recordInfo = JsonUtils.object();
		ArrayNode recordFederations = JsonUtils.array();
		ArrayNode recordCategories = JsonUtils.array();

		int ix1 = 0;
		for (String s : rowRecordNames) {
			JsonUtils.set(recordFederations, ix1++, s);
		}

		ArrayNode columns = JsonUtils.array();
		int categoryRecordsLength = 0;
		if (recordTable.length > 0) {
			categoryRecordsLength = recordTable[0].length;
			for (int j = 0; j < categoryRecordsLength; j++) {
				ObjectNode column = JsonUtils.object();
				ArrayNode columnCells = JsonUtils.array();
				for (int i = 0; i < recordTable.length; i++) {
					ObjectNode cell = JsonUtils.object();
					cell.put(Ranking.SNATCH.name(), "\u00a0");
					cell.put(Ranking.CLEANJERK.name(), "\u00a0");
					cell.put(Ranking.TOTAL.name(), "\u00a0");
					for (RecordEvent rec : recordTable[i][j]) {
						if (recordCategories.size() <= j || recordCategories.get(j) == null) {
							String string = Translator.translate("Record.CategoryTitle", rec.getAgeGrp(),
							        rec.getBwCatString());
							JsonUtils.set(recordCategories, j, string);
							column.put("cat", string);
						}
						Double recordValue = rec.getRecordValue();
						cell.put(rec.getRecordLift().name(), recordValue != null ? recordValue : 999.0D);

						if (challengedRecords.stream().anyMatch(cr -> cr.sameAs(rec))) {
							// logger.debug("rec found {}", rec);
							if (rec.getRecordLift() == Ranking.SNATCH && snatchRequest != null && recordValue != null
							        && snatchRequest > recordValue) {
								cell.put("snatchHighlight", "highlight");
							} else if (rec.getRecordLift() == Ranking.CLEANJERK && cjRequest != null
							        && recordValue != null
							        && cjRequest > +recordValue) {
								cell.put("cjHighlight", "highlight");
							} else if (rec.getRecordLift() == Ranking.TOTAL && totalRequest != null
							        && recordValue != null
							        && totalRequest > +recordValue) {
								cell.put("totalHighlight", "highlight");
							}
						} else {
							// logger.debug("rec {} not found in {}", rec, challengedRecords);
						}
					}
					JsonUtils.set(columnCells, i, cell);
				}
				column.set("records", columnCells);
				column.put("recordClass", "recordBox");
				JsonUtils.set(columns, j, column);
			}
		}

		int personalRecordsLength = 0;

		if (personalRecords) {
			personalRecordsLength = 1;
			ObjectNode column = JsonUtils.object();
			ArrayNode columnCells = JsonUtils.array();
			ObjectNode cell = JsonUtils.object();
			String string = Translator.translate("Record.PersonalBest");
			column.put("cat", string);

			cell.put(Ranking.SNATCH.name(), bestSnatch != null ? bestSnatch.toString() : "\u00a0");

			cell.put(Ranking.CLEANJERK.name(), bestCleanJerk != null ? bestCleanJerk.toString() : "\u00a0");
			cell.put(Ranking.TOTAL.name(), bestTotal != null ? bestTotal.toString() : "\u00a0");
			for (RecordEvent personal : personalEvents) {
				if (!challengedRecords.stream().anyMatch(challenged -> challenged.sameAs(personal))) {
					continue;
				}
				Double recordValue = personal.getRecordValue();
				if (personal.getRecordLift() == Ranking.SNATCH && snatchRequest != null
				        && recordValue != null && snatchRequest > recordValue) {
					cell.put("snatchHighlight", "highlight");
				} else if (personal.getRecordLift() == Ranking.CLEANJERK && cjRequest != null
				        && recordValue != null && cjRequest > recordValue) {
					cell.put("cjHighlight", "highlight");
				} else if (personal.getRecordLift() == Ranking.TOTAL && totalRequest != null
				        && recordValue != null && totalRequest > recordValue) {
					cell.put("totalHighlight", "highlight");
				}
			}
			JsonUtils.set(columnCells, 0, cell);
			column.set("records", columnCells);
			JsonUtils.set(columns, categoryRecordsLength, column);
			column.put("recordClass", "recordBoxPersonal");
		}

		recordInfo.set("recordNames", recordFederations);
		recordInfo.set("recordCategories", recordCategories);
		recordInfo.set("recordTable", columns);
		recordInfo.put("nbRecords", categoryRecordsLength + personalRecordsLength);

		return recordInfo;
	}

	public static List<RecordEvent> computeChallengedRecords(List<RecordEvent> eligibleRecords, Integer snatchRequest,
	        Integer cjRequest,
	        Integer totalRequest) {
		List<RecordEvent> challengedRecords = new ArrayList<>();
		if (eligibleRecords == null) {
			return challengedRecords;
		}
		challengedRecords
		        .addAll(eligibleRecords.stream()
		                .filter(rec -> rec.getRecordLift() == Ranking.SNATCH && snatchRequest != null
		                        && rec.getRecordValue() != null
		                        && snatchRequest > rec.getRecordValue())
		                .collect(Collectors.toList()));
		challengedRecords
		        .addAll(eligibleRecords.stream()
		                .filter(rec -> rec.getRecordLift() == Ranking.CLEANJERK && cjRequest != null
		                        && rec.getRecordValue() != null
		                        && cjRequest > rec.getRecordValue())
		                .collect(Collectors.toList()));
		challengedRecords
		        .addAll(eligibleRecords.stream()
		                .filter(rec -> rec.getRecordLift() == Ranking.TOTAL && totalRequest != null
		                        && rec.getRecordValue() != null
		                        && totalRequest > rec.getRecordValue())
		                .collect(Collectors.toList()));
		return challengedRecords;
	}

	public static List<RecordEvent> computeDisplayableRecordsForAthlete(Athlete curAthlete) {
		List<RecordEvent> records = RecordRepository.findFiltered(curAthlete.getGender(), curAthlete.getAge(),
		        curAthlete.getBodyWeight(), null, null);
		List<RecordEvent> ordinaryRecords = records.stream()
		        .filter(record -> !PersonalRecords.isPersonal(record))
		        .collect(Collectors.toList());
		List<RecordEvent> personalRecords = RecordRepository.findPersonalRecords(PersonalRecords.identityFor(curAthlete));
		logger.debug("initial records fetched {} {} {} {}", curAthlete.getGender(), curAthlete.getAge(),
		        curAthlete.getBodyWeight(), records);

		// remove duplicates for each kind of record, keep largest.
		// Beware: must take federation into account.
		Map<String, RecordEvent> cleanMap = new HashMap<>();
		for (RecordEvent r : ordinaryRecords) {
			RecordEvent curMax = cleanMap.get(r.getKey());
			if (curMax == null || r.getRecordValue() > curMax.getRecordValue()) {
				logger.debug("updating {} {}", r.getKey(), r.getRecordValue());
				cleanMap.put(r.getKey(), r);
			} else {
				logger.debug("DISCARDING {} {}", r.getKey(), r.getRecordValue());
			}
		}
		List<RecordEvent> displayable = new ArrayList<>(cleanMap.values());
		displayable.addAll(personalRecords);
		return displayable;
	}

	public static List<RecordEvent> computeEligibleRecordsForAthlete(Athlete curAthlete) {
		Collection<RecordEvent> candidateRecords = computeDisplayableRecordsForAthlete(curAthlete);
		return filterEligibleRecordsForAthlete(curAthlete, candidateRecords);
	}

	/**
	 * Records that can be broken by at least one of the athletes, keeping the current (largest) value for each
	 * kind of record.
	 */
	public static List<RecordEvent> computeChallengeableRecords(Collection<Athlete> athletes) {
		Map<String, RecordEvent> best = new HashMap<>();
		if (athletes == null) {
			return new ArrayList<>();
		}
		for (Athlete a : athletes) {
			Double bw = a.getBodyWeight();
			if ((bw == null || bw < 0.01) && a.getCategory() != null) {
				// not weighed-in yet, use the registration category
				bw = a.getCategory().getMaximumWeight();
			}
			if (a.getGender() == null || bw == null) {
				continue;
			}
			List<RecordEvent> candidates = RecordRepository.findFiltered(a.getGender(), a.getAge(), bw, null, null);
			for (RecordEvent r : filterEligibleRecordsForAthlete(a, candidates)) {
				if (r.getRecordValue() == null) {
					continue;
				}
				RecordEvent curMax = best.get(r.getKey());
				if (curMax == null || r.getRecordValue() > curMax.getRecordValue()) {
					best.put(r.getKey(), r);
				}
			}
		}
		List<RecordEvent> records = new ArrayList<>(best.values());
		Comparator<RecordEvent> order = Comparator
		        .comparing(RecordEvent::getRecordFederation, Comparator.nullsLast(Comparator.naturalOrder()))
		        .thenComparing(RecordEvent::getRecordName, Comparator.nullsLast(Comparator.naturalOrder()))
		        .thenComparing(RecordEvent::getGender, Comparator.nullsLast(Comparator.naturalOrder()))
		        .thenComparingInt(RecordEvent::getAgeGrpUpper)
		        .thenComparingInt(RecordEvent::getAgeGrpLower)
		        .thenComparing(RecordEvent::getBwCatUpper, Comparator.nullsLast(Comparator.naturalOrder()))
		        .thenComparingInt(r -> r.getRecordLift().ordinal());
		records.sort(order);
		return records;
	}

	public static List<RecordEvent> keepCurrentCompetitionProvisionalRecords(Collection<RecordEvent> records,
	        String currentEvent) {
		return keepCurrentCompetitionProvisionalRecords(records, currentEvent, null, null);
	}

	public static List<RecordEvent> keepCurrentCompetitionProvisionalRecords(Collection<RecordEvent> records,
	        String currentEvent, LocalDate competitionDate, LocalDate competitionEndDate) {
		if (records == null) {
			return null;
		}
		return records.stream()
		        .filter(record -> isCurrentCompetitionProvisionalRecord(record, currentEvent, competitionDate,
		                competitionEndDate))
		        .collect(Collectors.toList());
	}

	public static List<RecordEvent> keepCurrentCompetitionRecords(Collection<RecordEvent> records,
	        String currentEvent, LocalDate competitionDate, LocalDate competitionEndDate) {
		if (records == null) {
			return null;
		}
		return records.stream()
		        .filter(record -> isCurrentCompetitionRecord(record, currentEvent, competitionDate,
		                competitionEndDate))
		        .collect(Collectors.toList());
	}

	public static boolean isCurrentCompetitionProvisionalRecord(RecordEvent record, String currentEvent) {
		return isCurrentCompetitionProvisionalRecord(record, currentEvent, null, null);
	}

	public static boolean isCurrentCompetitionProvisionalRecord(RecordEvent record, String currentEvent,
	        LocalDate competitionDate, LocalDate competitionEndDate) {
		if (record == null || !RecordRepository.isProvisional(record)) {
			return false;
		}
		return isCurrentCompetitionRecord(record, currentEvent, competitionDate, competitionEndDate);
	}

	public static boolean isCurrentCompetitionRecord(RecordEvent record, String currentEvent,
	        LocalDate competitionDate, LocalDate competitionEndDate) {
		if (record == null) {
			return false;
		}
		if (competitionDate != null) {
			return isWithinCompetitionDates(record, competitionDate, competitionEndDate);
		}
		String recordEvent = record.getEvent();
		return recordEvent != null && !recordEvent.isBlank() && currentEvent != null && !currentEvent.isBlank()
		        && recordEvent.trim().equals(currentEvent.trim());
	}

	private static boolean isWithinCompetitionDates(RecordEvent record, LocalDate competitionDate,
	        LocalDate competitionEndDate) {
		if (record == null || record.getRecordDate() == null) {
			return false;
		}
		LocalDate effectiveEndDate = competitionEndDate != null ? competitionEndDate : competitionDate;
		return !record.getRecordDate().isBefore(competitionDate)
		        && !record.getRecordDate().isAfter(effectiveEndDate);
	}

	public static List<RecordEvent> filterEligibleRecordsForAthlete(Athlete curAthlete,
	        Collection<RecordEvent> candidateRecords) {
		List<RecordEvent> records;
		// logger.debug("candidate records {}", candidateRecords);
		String federationCodes = curAthlete.getFederationCodes();

		Set<String> athleteFederations;
		if (federationCodes == null || federationCodes.isBlank()) {
			athleteFederations = Set.of();
		} else {
			federationCodes = federationCodes.replaceAll("[ ]*,[ ]*", ",");
			athleteFederations = new HashSet<>(Arrays.asList(federationCodes.split("[,;]")));
		}
		// logger.debug(" *** athlete {} agegroups {} federations {}", curAthlete.getShortName(),
		// curAthlete.getEligibleCategories(), athleteFederations);
		records = candidateRecords.stream()
		        // .peek(c -> logger.debug("{} {}",c.getAgeGrp(), c.getRecordFederation()))
		        .filter(c -> PersonalRecords.isPersonal(c)
		                || athleteFederations.isEmpty()
		                || athleteFederations.contains(c.getRecordFederation()))
		        .collect(Collectors.toList());
		// logger.debug("retained records {}", records);
		return records;
	}

	private static String getRowOrder(String recordName, String fileName) {
		ArrayList<String> recordOrder = RecordConfig.getCurrent().getRecordOrder();
		return Integer.toString(recordOrder.indexOf(recordName));
	}

}
