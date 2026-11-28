/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.crudui;

import org.slf4j.LoggerFactory;
import org.vaadin.crudui.crud.CrudOperation;
import org.vaadin.crudui.layout.impl.WindowBasedCrudLayout;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ModalityMode;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.orderedlayout.BoxSizing;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import app.owlcms.i18n.Translator;
import ch.qos.logback.classic.Logger;

/**
 * The Class OwlcmsGridLayout.
 */
@SuppressWarnings("serial")
public class OwlcmsGridLayout extends WindowBasedCrudLayout {

	@SuppressWarnings("unused")
	final private static Logger logger = (Logger) LoggerFactory.getLogger(OwlcmsGridLayout.class);
	
	private OwlcmsCrudGrid<?> owlcmsCrudGrid;
	private H3 dialogCaption;
	private Component pendingCaptionBadge;
	private boolean dialogCloseOnOutsideClick = true;
	private Runnable dialogCloseAction;

	/**
	 * Instantiates a new owlcms crudGrid layout.
	 *
	 * @param aClass the a class
	 */
	public OwlcmsGridLayout(Class<?> aClass) {
		this.mainLayout = getContent();
		this.mainLayout.removeAll();
		this.mainLayout.setBoxSizing(BoxSizing.BORDER_BOX);

		// getContent().setPadding(false);
		// ((ThemableLayout) getContent()).setMargin(false);
		// ((HasComponents) getContent()).add(mainLayout);

		this.mainLayout.setSizeFull();
		this.mainLayout.setMargin(false);
		this.mainLayout.setPadding(false);
		this.mainLayout.setSpacing(false);
		setSizeFull();

		this.headerLayout.setVisible(false);
		this.headerLayout.setSpacing(true);
		this.headerLayout.setMargin(true);
		this.headerLayout.setId("headerLayout");

		this.toolbarLayout.setVisible(false);
		this.headerLayout.add(this.toolbarLayout);

		this.filterLayout.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
		this.filterLayout.setVisible(false);
		this.filterLayout.setSpacing(true);
		hideSearchIcon();
		this.headerLayout.add(this.filterLayout);
		this.mainLayout.add(this.headerLayout);

		this.mainComponentLayout.setWidth("100%");
		this.mainComponentLayout.setHeight("100%");
		this.mainComponentLayout.setMargin(false);
		this.mainComponentLayout.setPadding(false);
		this.mainComponentLayout.setBoxSizing(BoxSizing.BORDER_BOX);
		this.mainLayout.add(this.mainComponentLayout);
		this.mainLayout.expand(this.mainComponentLayout);
		this.mainComponentLayout.setId("mainComponentLayout");
		this.mainLayout.setId("mainLayout");

		setWindowCaption(CrudOperation.ADD, Translator.translate("Add_title", aClass.getSimpleName()));
		setWindowCaption(CrudOperation.UPDATE, Translator.translate("Update_title", aClass.getSimpleName()));
		setWindowCaption(CrudOperation.DELETE, Translator.translate("Delete_title", aClass.getSimpleName()));
	}

	public Component getFilterLayout() {
		return this.filterLayout;
	}

	public Component getHeaderLayout() {
		return this.headerLayout;
	}

	/**
	 * Remove the magnifier that the crudui library inserts in front of the filters. It is purely
	 * decorative and not clickable, so it is dropped on every crud page.
	 */
	private void hideSearchIcon() {
		this.filterLayout.getChildren()
		        .filter(c -> c instanceof Icon)
		        .findFirst()
		        .ifPresent(this.filterLayout::remove);
	}

	public Component getMainLayout() {
		return this.mainLayout;
	}

	public Component getToolbarLayout() {
		return this.toolbarLayout;
	}

	/**
	 * Set the associated OwlcmsCrudGrid for dialog close callbacks.
	 */
	public void setOwlcmsCrudGrid(OwlcmsCrudGrid<?> grid) {
		this.owlcmsCrudGrid = grid;
	}

	public void setDialogCloseOnOutsideClick(boolean closeOnOutsideClick) {
		this.dialogCloseOnOutsideClick = closeOnOutsideClick;
	}

	public void setDialogCloseAction(Runnable closeAction) {
		this.dialogCloseAction = closeAction;
	}

	public void updateDialogCaption(String caption) {
		if (this.dialogCaption != null) {
			this.dialogCaption.setText(caption);
		}
	}

	public void showForm(CrudOperation operation, Component form, String caption, Component captionBadge) {
		this.pendingCaptionBadge = captionBadge;
		try {
			showForm(operation, form, caption);
		} finally {
			this.pendingCaptionBadge = null;
		}
	}

	@Override
	public void showDialog(String caption, Component form) {
		VerticalLayout dialogLayout = new VerticalLayout(form);
		dialogLayout.setWidth("100%");
		dialogLayout.setMargin(false);
		dialogLayout.setPadding(false);

		this.dialogCaption = new H3(caption);
		this.dialogCaption.getStyle().set("margin-top", "0");
		this.dialogCaption.getStyle().set("margin-bottom", "0");
		if (this.pendingCaptionBadge != null) {
			this.dialogCaption.add(this.pendingCaptionBadge);
		}
		this.dialog = new Dialog(this.dialogCaption, dialogLayout);
		// Closing the form must also detach all subsequently opened confirmations.
		this.dialog.setModality(ModalityMode.STRICT);
		this.dialog.setWidth(this.formWindowWidth);
		this.dialog.setCloseOnOutsideClick(true);
		this.dialog.setCloseOnEsc(true);
		this.dialog.addDialogCloseActionListener(event -> {
			if (this.dialogCloseOnOutsideClick) {
				if (this.dialogCloseAction != null) {
					this.dialogCloseAction.run();
				} else {
					event.getSource().close();
				}
			}
		});
		
		// Add dialog close listener for focus management
		if (this.owlcmsCrudGrid != null) {
			this.dialog.addOpenedChangeListener(e -> {
				if (!e.isOpened()) {
					this.owlcmsCrudGrid.handleDialogClose();
				}
			});
		}
		
		this.dialog.open();
	}
}
