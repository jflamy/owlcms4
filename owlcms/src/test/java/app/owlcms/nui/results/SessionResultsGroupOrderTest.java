package app.owlcms.nui.results;

import static org.junit.Assert.assertEquals;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import app.owlcms.components.GroupSelectionMode;
import app.owlcms.data.group.Group;

public class SessionResultsGroupOrderTest {

	@Test
	public void completedSessionsComeFirstWithMostRecentCompletionFirst() {
		LocalDateTime now = LocalDateTime.of(2026, 11, 7, 20, 0);
		Group olderCompleted = group("older", true, now.minusHours(2), now.minusDays(1));
		Group newerCompleted = group("newer", true, now.minusHours(1), now.minusDays(2));
		Group scheduled = group("scheduled", false, null, now.plusDays(1));
		Group unscheduled = group("unscheduled", false, null, null);
		List<Group> groups = new ArrayList<>(
		        List.of(scheduled, olderCompleted, unscheduled, newerCompleted));

		List<Group> sorted = SessionResultsGroupOrder.sortedGroups(groups, List.of());

		assertEquals(List.of("newer", "older", "scheduled", "unscheduled"),
		        sorted.stream().map(Group::getName).toList());
	}

	@Test
	public void unscheduledSessionsUseDescendingNaturalNameOrder() {
		Group session1 = group("1 WHITE", false, null, null);
		Group session2 = group("2 WHITE", false, null, null);
		Group session10 = group("10 WHITE", false, null, null);
		List<Group> groups = new ArrayList<>(List.of(session1, session2, session10));

		List<Group> sorted = SessionResultsGroupOrder.sortedGroups(groups, List.of());

		assertEquals(List.of("10 WHITE", "2 WHITE", "1 WHITE"),
		        sorted.stream().map(Group::getName).toList());
	}

	@Test
	public void doneFirstSessionSelectionCreatesDoneAndNotDoneSections() {
		Group finished = new Group("5 WHITE", null, null);
		finished.setDone(true);
		Group active = new Group("6 WHITE", null, null);
		active.setDone(false);
		Group unfinished = new Group("7 WHITE", null, null);
		unfinished.setDone(false);

		List<List<Group>> sections = GroupSelectionMode.DONE_FIRST
		        .applySections(new ArrayList<>(List.of(active, finished, unfinished)));

		assertEquals(List.of("5 WHITE"), sections.get(0).stream().map(Group::getName).toList());
		assertEquals(List.of("6 WHITE", "7 WHITE"),
		        sections.get(1).stream().map(Group::getName).toList());
	}

	@Test
	public void notDoneFirstAndSingleGroupSectionsOmitEmptySections() {
		Group finished = new Group("5 WHITE", null, null);
		finished.setDone(true);
		Group active = new Group("6 WHITE", null, null);
		active.setDone(false);

		List<List<Group>> notDoneFirst = GroupSelectionMode.NOT_DONE_FIRST
		        .applySections(List.of(finished, active));
		assertEquals(2, notDoneFirst.size());
		assertEquals(List.of("6 WHITE"), notDoneFirst.get(0).stream().map(Group::getName).toList());
		assertEquals(List.of("5 WHITE"), notDoneFirst.get(1).stream().map(Group::getName).toList());

		List<List<Group>> allDone = GroupSelectionMode.DONE_FIRST.applySections(List.of(finished));
		assertEquals(1, allDone.size());
		assertEquals(List.of("5 WHITE"), allDone.get(0).stream().map(Group::getName).toList());

		assertEquals(List.of(), GroupSelectionMode.DONE_ONLY.applySections(List.of(active)));
	}

	private static Group group(String name, boolean done, LocalDateTime completed, LocalDateTime scheduled) {
		Group group = new Group(name);
		group.setDone(done);
		group.setLastCJDecisionTime(completed);
		group.setCompetitionTime(scheduled);
		return group;
	}
}
