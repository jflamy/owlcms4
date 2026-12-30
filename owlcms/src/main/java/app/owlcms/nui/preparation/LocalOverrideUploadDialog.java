/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.preparation;

import java.util.Locale;

import org.slf4j.LoggerFactory;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.H5;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.Notification.Position;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.Command;
import com.vaadin.flow.server.streams.UploadHandler;

import app.owlcms.apputils.NotificationUtils;
import app.owlcms.audit.AuditContext;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.components.elements.RestartProgress;
import app.owlcms.data.config.ConfigRepository;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.RestartUtils;
import ch.qos.logback.classic.Logger;

/**
 * Saves an uploaded zip of override files in the database. The uploaded file is held until the user confirms; OWLCMS
 * then saves it and restarts, because the zip is extracted at startup and some of its files are only read then.
 */
@SuppressWarnings("serial")
public class LocalOverrideUploadDialog extends Dialog {

	final static Logger logger = (Logger) LoggerFactory.getLogger(LocalOverrideUploadDialog.class);
	/** leaves time for the restart notification to reach the browser */
	private static final long RESTART_NOTICE_MS = 2000L;
	private final UI ui;
	private final Locale capturedLocale;
	private final AuditOrigin origin;
	private final Upload upload;
	private final TextArea errors;
	private final Button confirmButton;
	private byte[] pendingZip;

	/** Call on the UI thread. */
	public LocalOverrideUploadDialog(UI ui) {
		this.ui = ui;
		this.capturedLocale = OwlcmsSession.getLocale();
		this.origin = AuditOrigin.fromUi("local override upload");

		H5 warning = new H5(Translator.translate("ManageOwlcms.RestartWarning"));
		warning.getStyle().set("color", "red");

		this.errors = new TextArea(Translator.translate("Errors"));
		this.errors.setHeight("20ex");
		this.errors.setWidth("80em");
		this.errors.setVisible(false);

		// the upload callbacks are not on the UI thread
		UploadHandler uploadHandler = UploadHandler.inMemory((metadata, bytes) -> {
			logger.info("zip type {}", metadata.contentType());
			updateUi(() -> setPendingZip(bytes));
		}).whenStart(() -> updateUi(this::uploadStarted));

		this.upload = new Upload(uploadHandler);
		this.upload.setWidth("40em");
		this.upload.setAcceptedMimeTypes("application/zip", "application/x-zip-compressed");
		this.upload.setMaxFiles(1);
		this.upload.setUploadButton(new Button(Translator.translate("Config.Select")));
		this.upload.addFileRemovedListener(e -> setPendingZip(null));

		H3 title = new H3(Translator.translate("Config.Select"));
		add(new VerticalLayout(title, warning, this.upload, this.errors));

		Button cancelButton = new Button(Translator.translate("Cancel"), e -> close());
		this.confirmButton = new Button(Translator.translate("ImportJson.ImportAndRestart"), e -> confirmed());
		this.confirmButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);
		this.confirmButton.setEnabled(false);
		getFooter().add(cancelButton, this.confirmButton);
	}

	private void uploadStarted() {
		setPendingZip(null);
		this.errors.clear();
		this.errors.setVisible(false);
	}

	private void setPendingZip(byte[] zip) {
		this.pendingZip = zip;
		this.confirmButton.setEnabled(zip != null);
	}

	/** On the UI thread. The zip is checked and saved in the background. */
	private void confirmed() {
		byte[] zip = this.pendingZip;
		if (zip == null) {
			return;
		}
		setPendingZip(null);
		close();
		RestartProgress progress = new RestartProgress(Translator.translate("Config.UploadLabel"));
		Notification saving = NotificationUtils.progressNotification(progress, Position.MIDDLE);
		Thread.ofVirtual().name("LocalOverrideUpload").start(() -> saveAndRestart(zip, saving, progress));
	}

	/** Background thread. Once the zip has been saved, the restart takes place whatever happens to the page. */
	private void saveAndRestart(byte[] zip, Notification saving, RestartProgress progress) {
		try {
			ConfigRepository.saveLocalOverrideZip(zip, this.origin);
		} catch (Throwable e) {
			logger.error("cannot save the local override zip {}", LoggerUtils.stackTrace(e));
			String message = LoggerUtils.exceptionMessage(e);
			updateUi(() -> saveFailed(saving, message));
			return;
		}
		String restarting = Translator.translate("Platform.Restarting", this.capturedLocale);
		updateUi(() -> NotificationUtils.beginRestarting(this.ui, progress, restarting, 0));
		try {
			Thread.sleep(RESTART_NOTICE_MS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		AuditContext.run(this.origin.actor(), this.origin.cause(),
		        () -> RestartUtils.triggerRestart("local override zip uploaded"));
	}

	private void saveFailed(Notification saving, String message) {
		saving.close();
		this.errors.setValue(message);
		this.errors.setVisible(true);
		this.upload.clearFileList();
		open();
	}

	/** The page may have been closed since the dialog was opened; the caller carries on. */
	private void updateUi(Command command) {
		try {
			this.ui.access(command);
		} catch (UIDetachedException e) {
			logger.info("System Settings page no longer open: {}", LoggerUtils.exceptionMessage(e));
		}
	}

}
