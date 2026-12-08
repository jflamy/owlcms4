package app.owlcms.components;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import app.owlcms.data.group.Group;
import app.owlcms.fieldofplay.SessionSelectionOrder;

public enum GroupSelectionMode {
	DONE_ONLY,
	NOT_DONE_ONLY,
	DONE_FIRST,
	NOT_DONE_FIRST,
	PLATFORM_NOT_DONE_FIRST;

	public List<Group> apply(List<Group> groups) {
		return switch (this) {
			case DONE_ONLY -> groups.stream().filter(group -> Boolean.TRUE.equals(group.isDone())).toList();
			case NOT_DONE_ONLY -> groups.stream().filter(group -> !Boolean.TRUE.equals(group.isDone())).toList();
			case DONE_FIRST -> groups.stream().sorted(doneComparator(true)).toList();
			case NOT_DONE_FIRST -> groups.stream().sorted(doneComparator(false)).toList();
			case PLATFORM_NOT_DONE_FIRST -> SessionSelectionOrder.order(groups, null, Group::isDone);
		};
	}

	public List<List<Group>> applySections(List<Group> groups) {
		if (this != DONE_FIRST && this != NOT_DONE_FIRST) {
			List<Group> ordered = apply(groups);
			return ordered.isEmpty() ? List.of() : List.of(ordered);
		}

		List<Group> done = new ArrayList<>();
		List<Group> notDone = new ArrayList<>();
		for (Group group : groups) {
			if (Boolean.TRUE.equals(group.isDone())) {
				done.add(group);
			} else {
				notDone.add(group);
			}
		}

		if (this == DONE_FIRST) {
			return sections(done, notDone);
		}
		return sections(notDone, done);
	}

	private static List<List<Group>> sections(List<Group> first, List<Group> second) {
		List<List<Group>> sections = new ArrayList<>();
		if (!first.isEmpty()) {
			sections.add(List.copyOf(first));
		}
		if (!second.isEmpty()) {
			sections.add(List.copyOf(second));
		}
		return List.copyOf(sections);
	}

	private static Comparator<Group> doneComparator(boolean doneFirst) {
		return Comparator.comparingInt(group -> Boolean.TRUE.equals(group.isDone()) == doneFirst ? 0 : 1);
	}
}