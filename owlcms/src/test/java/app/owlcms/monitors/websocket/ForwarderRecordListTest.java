package app.owlcms.monitors.websocket;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.Test;

import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.records.PersonalRecords;
import app.owlcms.data.records.RecordEvent;

/** The records sent to the trackers, for the banner of their attempt board. */
public class ForwarderRecordListTest {

	@Test
	public void hasWhatIsNeededToNameTheRecords() {
		List<Map<String, Object>> list = ForwarderPayloadBuilder.recordList(List.of(
		        record("IWF", "World", Ranking.SNATCH), record("IWF", "Olympic", Ranking.TOTAL)));

		assertEquals(List.of(
		        Map.of("recordName", "World", "recordLift", "SNATCH", "ageGrp", "SR", "bwCatString", "63"),
		        Map.of("recordName", "Olympic", "recordLift", "TOTAL", "ageGrp", "SR", "bwCatString", "63")), list);
	}

	@Test
	public void leavesOutThePersonalBests() {
		assertEquals(List.of(), ForwarderPayloadBuilder.recordList(
		        List.of(record(PersonalRecords.FEDERATION, "M1234", Ranking.SNATCH))));
		assertEquals(List.of(), ForwarderPayloadBuilder.recordList(null));
	}

	private static RecordEvent record(String federation, String name, Ranking lift) {
		RecordEvent record = new RecordEvent();
		record.setRecordFederation(federation);
		record.setRecordName(name);
		record.setRecordLift(lift);
		record.setAgeGrp("SR");
		record.setBwCatString("63");
		return record;
	}
}
