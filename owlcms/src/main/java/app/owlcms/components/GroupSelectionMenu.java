/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.components;

import java.util.List;
import java.util.function.Consumer;

import org.slf4j.LoggerFactory;

import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.contextmenu.SubMenu;
import com.vaadin.flow.component.html.Hr;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;

import app.owlcms.data.group.Group;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.SessionSelectionOrder;
import app.owlcms.i18n.Translator;
import ch.qos.logback.classic.Logger;

@SuppressWarnings("serial")
public class GroupSelectionMenu extends MenuBar {

	Logger logger = (Logger) LoggerFactory.getLogger(GroupSelectionMenu.class);

	public GroupSelectionMenu(List<Group> groups, Group curGroup, FieldOfPlay fop2,
	        Consumer<Group> whenChecked, Consumer<Group> whenUnselected) {
		this(groups, curGroup, fop2, whenChecked, whenUnselected, createUnselectedIcon(), Translator.translate("NoGroup"),
		        GroupSelectionMode.PLATFORM_NOT_DONE_FIRST);
	}

	public GroupSelectionMenu(List<Group> groups, Group curGroup, FieldOfPlay fop2,
	        Consumer<Group> whenChecked, Consumer<Group> whenUnselected, Icon unselectedIcon, String unselectedLabel) {
		this(groups, curGroup, fop2, whenChecked, whenUnselected, unselectedIcon, unselectedLabel, null);
	}

	public GroupSelectionMenu(List<Group> groups, Group curGroup, FieldOfPlay fop2,
	        Consumer<Group> whenChecked, Consumer<Group> whenUnselected, Icon unselectedIcon, String unselectedLabel,
	        GroupSelectionMode mode) {
		this.getStyle().set("flex-shrink", "0");
		MenuItem item;
		if (curGroup != null) {
			// logger.debug(curGroup.toString());
			item = this.addItem(curGroup.getName() + "\u2003\u25bd");
			this.addThemeVariants(MenuBarVariant.LUMO_SMALL);
		} else {
			// logger.debug("null group");
			item = this.addItem(Translator.translate("Group") + "\u2003\u25bc");
			this.addThemeVariants(MenuBarVariant.LUMO_SMALL, MenuBarVariant.LUMO_PRIMARY);
		}
		SubMenu subMenu = item.getSubMenu();
		MenuItem currentlyChecked[] = { null };
		if (mode == GroupSelectionMode.PLATFORM_NOT_DONE_FIRST) {
			String currentPlatformName = fop2 != null ? fop2.getName() : null;
			List<List<Group>> sections = SessionSelectionOrder.groupSections(groups, currentPlatformName, Group::isDone);
			boolean multiplePlatforms = SessionSelectionOrder.hasMultiplePlatforms(groups);
			for (int i = 0; i < sections.size(); i++) {
				if (i > 0) {
					addSeparator(subMenu);
				}
				for (Group g : sections.get(i)) {
					addGroupItem(subMenu, item, curGroup, g, SessionSelectionOrder.formatLabel(g, multiplePlatforms),
					        whenChecked, currentlyChecked);
				}
			}
		} else {
			List<List<Group>> sections = mode != null ? mode.applySections(groups)
			        : (groups.isEmpty() ? List.of() : List.of(groups));
			for (int i = 0; i < sections.size(); i++) {
				if (i > 0) {
					addSeparator(subMenu);
				}
				for (Group g : sections.get(i)) {
					addGroupItem(subMenu, item, curGroup, g, describedName(g), whenChecked, currentlyChecked);
				}
			}
		}
		addSeparator(subMenu);

		HorizontalLayout hl = new HorizontalLayout();
		if (unselectedIcon != null) {
			hl.add(unselectedIcon);
		}
		hl.add(new NativeLabel(unselectedLabel));

		hl.setPadding(false);
		hl.setMargin(false);
		hl.getElement().setAttribute("style", "margin: 0; padding: 0");
		hl.setAlignItems(Alignment.CENTER);
		MenuItem item3 = subMenu.addItem(hl,
		        e -> {
			        if (!e.isFromClient()) {
				        return;
			        }
			        if (currentlyChecked[0] != null) {
				        currentlyChecked[0].setChecked(false);
			        }
			        whenUnselected.accept(null);
			        item.setText(Translator.translate("Group") + "\u2003\u25bd");
			        this.addThemeVariants(MenuBarVariant.LUMO_SMALL, MenuBarVariant.LUMO_PRIMARY);
		        });
		item3.setCheckable(false);
		item.setEnabled(true);
	}

	private void addGroupItem(SubMenu subMenu, MenuItem rootItem, Group curGroup, Group group, String label,
	        Consumer<Group> whenChecked, MenuItem[] currentlyChecked) {
		MenuItem subItem = subMenu.addItem(
		        label,
		        e -> {
			        if (!e.isFromClient()) {
				        return;
			        }
			        whenChecked.accept(group);
			        if (currentlyChecked[0] != null) {
				        currentlyChecked[0].setChecked(false);
			        }
			        e.getSource().setChecked(true);
			        currentlyChecked[0] = e.getSource();
			        rootItem.setText(group.getName() + "\u2003\u25bd");
			        this.removeThemeVariants(MenuBarVariant.LUMO_PRIMARY);
		        });
		subItem.setCheckable(true);
		subItem.setChecked(group.compareTo(curGroup) == 0);
		subItem.getElement().setAttribute("style", "margin: 0px; padding: 0px");
		if (group.compareTo(curGroup) == 0) {
			currentlyChecked[0] = subItem;
		}
	}

	private void addSeparator(SubMenu subMenu) {
		Hr ruler = new Hr();
		ruler.getElement().setAttribute("style",
		        "width: calc(100% - 2em); height: 1px; margin: 0.35em 1em; "
		                + "background: var(--lumo-contrast-30pct); border: 0;");
		MenuItem separator = subMenu.addItem(ruler);
		separator.getElement().setAttribute("style",
		        "margin: 0; padding: 0; width: 100%; pointer-events: none;");
		separator.setCheckable(false);
	}

	private static Icon createUnselectedIcon() {
		Icon icon = new Icon(VaadinIcon.CLOSE_SMALL);
		icon.getElement().setAttribute("style", "margin: 0px; padding: 0px");
		return icon;
	}

	private String describedName(Group g) {
		String desc = g.getDescription();
		if (desc == null || desc.isBlank()) {
			return g.getName();
		} else {
			return g.getName() + " - " + g.getDescription();
		}
	}

}
