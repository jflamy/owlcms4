/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/

package app.owlcms.nui.shared;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Timer;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import org.slf4j.LoggerFactory;
import org.vaadin.crudui.crud.CrudListener;
import org.vaadin.crudui.crud.impl.GridCrud;

import com.google.common.collect.ImmutableList;
import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasStyle;
import com.vaadin.flow.component.ModalityMode;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.contextmenu.SubMenu;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.Grid.Column;
import com.vaadin.flow.component.grid.GridSortOrder;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.Notification.Position;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.SortDirection;
import com.vaadin.flow.data.renderer.LitRenderer;
import com.vaadin.flow.data.renderer.Renderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.dom.Style;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.Location;
import com.vaadin.flow.router.OptionalParameter;
import com.vaadin.flow.router.QueryParameters;

import app.owlcms.access.AccessUi;
import app.owlcms.access.Permission;
import app.owlcms.apputils.NotificationUtils;
import app.owlcms.apputils.queryparameters.BaseContent;
import app.owlcms.apputils.queryparameters.SoundParametersReader;
import app.owlcms.audit.FopAudit;
import app.owlcms.components.ConfirmationDialog;
import app.owlcms.components.elements.BreakTimerElement;
import app.owlcms.components.elements.PassiveDecisionElement;
import app.owlcms.components.elements.PassiveTimerElement;
import app.owlcms.components.elements.TimerElement;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.RecordsRebuild;
import app.owlcms.fieldofplay.IBreakTimer;
import app.owlcms.fieldofplay.IProxyTimer;
import app.owlcms.fieldofplay.ClockAllocation;
import app.owlcms.i18n.Translator;
import app.owlcms.nui.crudui.OwlcmsCrudFormFactory;
import app.owlcms.nui.crudui.OwlcmsCrudGrid;
import app.owlcms.nui.crudui.OwlcmsGridLayout;
import app.owlcms.nui.lifting.AnnouncerContent;
import app.owlcms.nui.lifting.AthleteCardFormFactory;
import app.owlcms.nui.lifting.MarshallContent;
import app.owlcms.nui.lifting.TimekeeperContent;
import app.owlcms.nui.lifting.UIEventProcessor;
import app.owlcms.uievents.BreakDisplay;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.JuryDeliberationEventType;
import app.owlcms.uievents.JuryRejectionReasons;
import app.owlcms.uievents.ReviewLabels;
import app.owlcms.uievents.UIEvent;
import app.owlcms.utils.DelayTimer;
import app.owlcms.utils.IdUtils;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.NaturalOrderComparator;
import app.owlcms.utils.URLUtils;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;

/**
 * Class AthleteGridContent.
 *
 * Initialization order is - content class is created - wrapping app layout is created if not present - this content is inserted in the app layout slot
 *
 */
@SuppressWarnings("serial")
@CssImport(value = "./styles/athlete-grid.css")
public abstract class AthleteGridContent extends BaseContent
        implements CrudListener<Athlete>, OwlcmsContent, SoundParametersReader, UIEventProcessor, IAthleteEditing,
        BreakDisplay {

	final private static Logger logger = (Logger) LoggerFactory.getLogger(AthleteGridContent.class);
	final private static Logger uiEventLogger = (Logger) LoggerFactory.getLogger("UI" + logger.getName());
	private static final String TRACE_HEADER_CLIENT_RENDER_SCRIPT = "return new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(() => {"
	        + " const text = el => (el && el.innerText ? el.innerText.trim().replace(/\\s+/g, ' ') : '');"
	        + " const name = text(this.querySelector('[data-testid=\\\"current-athlete-name\\\"]'));"
	        + " const attempt = text(this.querySelector('[data-testid=\\\"current-athlete-attempt\\\"]'));"
	        + " const weight = text(this.querySelector('[data-testid=\\\"current-athlete-weight\\\"]'));"
	        + " resolve(\"name='\" + name + \"' attempt='\" + attempt + \"' weight='\" + weight + \"'\");"
	        + "})));";
	private static final String TRACE_GRID_CLIENT_RENDER_SCRIPT = "return new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(() => {"
	        + " const grid = this;"
	        + " const text = el => (el && el.innerText ? el.innerText.trim().replace(/\\s+/g, ' ') : '');"
	        + " const yellowSpan = grid.querySelector('span.yellow');"
	        + " const weight = text(yellowSpan);"
	        + " const yellowCell = yellowSpan ? yellowSpan.closest('vaadin-grid-cell-content') : null;"
	        + " const yellowSlot = yellowCell ? yellowCell.getAttribute('slot') : null;"
	        + " const slotEl = grid.shadowRoot && yellowSlot ? grid.shadowRoot.querySelector('slot[name=\\\"' + yellowSlot + '\\\"]') : null;"
	        + " const tr = slotEl ? slotEl.closest('tr') : null;"
	        + " const firstSlot = tr ? tr.querySelector('td slot') : null;"
	        + " const firstSlotName = firstSlot ? firstSlot.getAttribute('name') : null;"
	        + " const firstCell = firstSlotName ? grid.querySelector('vaadin-grid-cell-content[slot=\\\"' + firstSlotName + '\\\"]') : null;"
	        + " const startNumber = text(firstCell);"
	        + " const cells = grid.querySelectorAll('vaadin-grid-cell-content').length;"
	        + " resolve(\"cells=\" + cells + \" start='\" + startNumber + \"' weight='\" + weight + \"' gridCell='\" + startNumber + \"|\" + weight + \"'\");"
	        + "})));";
	static {
		logger.setLevel(Level.INFO);
		uiEventLogger.setLevel(Level.INFO);
	}

	public static String formatAttemptNumber(Athlete a) {
		Integer attemptsDone = a.getAttemptsDone();
		Integer attemptNumber = a.getAttemptNumber();
		return (attemptsDone >= 3)
		        ? ((attemptsDone >= 6) ? Translator.translate("Done")
		                : Translator.translate("C_and_J_number", attemptNumber))
		        : Translator.translate("Snatch_number", attemptNumber);
	}

	private static String computeLift(int i, Athlete a) {
		Integer lift = a.getActualLiftOrNull(i);
		Integer attemptsDone = a.getAttemptsDone();
		if (i == (attemptsDone + 1)) {
			return a.getRequestedWeightForAttempt(i).toString();
		} else if (lift == null) {
			return ("\u00a0");
		} else if (lift > 0) {
			return lift.toString();
		} else if (lift == 0) {
			return "-";
		} else {
			return "(" + Math.abs(lift) + ")";
		}
	}

	private String computeLiftClass(int i, Athlete a) {
		Integer lift = a.getActualLiftOrNull(i);
		Integer attemptsDone = a.getAttemptsDone();
		if (i == (attemptsDone + 1)) {
			FieldOfPlay fop = a.getFop();
			Athlete curAthlete = fop != null ? fop.getCurAthlete() : null;
			return a == curAthlete ? "yellow lift-action" : "next lift-action";
		} else if (lift == null) {
			return ("gray");
		} else if (lift > 0) {
			return "green" + liftActionClasses(i, a);
		} else if (lift == 0) {
			return "red";
		} else {
			return "red" + liftActionClasses(i, a);
		}
	}

	private String liftActionClasses(int liftNumber, Athlete athlete) {
		if (!isLiftReversalEnabled()) {
			return "";
		}
		boolean selected = this.selectedLiftNumber != null && this.selectedLiftNumber == liftNumber
		        && this.selectedLiftAthleteId != null && this.selectedLiftAthleteId.equals(athlete.getId());
		return selected ? " lift-action lift-selected" : " lift-action";
	}

	private static String computeNameClass(Athlete a) {
		FieldOfPlay fop = a.getFop();
		Athlete curAthlete = fop != null ? fop.getCurAthlete() : null;
		return a == curAthlete ? "bold" : "";
	}

	private Renderer<Athlete> createAttemptsRenderer() {
		return LitRenderer.<Athlete>of(
		        "<vaadin-horizontal-layout>" +
		                "<span class='${item.sn1class}' @click='${e => { e.stopPropagation(); const bounds = e.currentTarget.closest(\"vaadin-grid-cell-content\").getBoundingClientRect(); reverseLift(1, bounds.left, bounds.top); }}'>${item.sn1}</span>" +
		                "<span class='${item.sn2class}' @click='${e => { e.stopPropagation(); const bounds = e.currentTarget.closest(\"vaadin-grid-cell-content\").getBoundingClientRect(); reverseLift(2, bounds.left, bounds.top); }}'>${item.sn2}</span>" +
		                "<span class='${item.sn3class}' @click='${e => { e.stopPropagation(); const bounds = e.currentTarget.closest(\"vaadin-grid-cell-content\").getBoundingClientRect(); reverseLift(3, bounds.left, bounds.top); }}'>${item.sn3}</span>" +
		                "<span class='spacer'>\u00a0\u00a0\u00a0</span>" +
		                "<span class='${item.cj1class}' @click='${e => { e.stopPropagation(); const bounds = e.currentTarget.closest(\"vaadin-grid-cell-content\").getBoundingClientRect(); reverseLift(4, bounds.left, bounds.top); }}'>${item.cj1}</span>" +
		                "<span class='${item.cj2class}' @click='${e => { e.stopPropagation(); const bounds = e.currentTarget.closest(\"vaadin-grid-cell-content\").getBoundingClientRect(); reverseLift(5, bounds.left, bounds.top); }}'>${item.cj2}</span>" +
		                "<span class='${item.cj3class}' @click='${e => { e.stopPropagation(); const bounds = e.currentTarget.closest(\"vaadin-grid-cell-content\").getBoundingClientRect(); reverseLift(6, bounds.left, bounds.top); }}'>${item.cj3}</span>" +
		                "</vaadin-horizontal-layout>")
		        .withProperty("sn1", (a) -> computeLift(1, a))
		        .withProperty("sn2", (a) -> computeLift(2, a))
		        .withProperty("sn3", (a) -> computeLift(3, a))
		        .withProperty("cj1", (a) -> computeLift(4, a))
		        .withProperty("cj2", (a) -> computeLift(5, a))
		        .withProperty("cj3", (a) -> computeLift(6, a))
		        .withProperty("sn1class", (a) -> computeLiftClass(1, a))
		        .withProperty("sn2class", (a) -> computeLiftClass(2, a))
		        .withProperty("sn3class", (a) -> computeLiftClass(3, a))
		        .withProperty("cj1class", (a) -> computeLiftClass(4, a))
		        .withProperty("cj2class", (a) -> computeLiftClass(5, a))
		        .withProperty("cj3class", (a) -> computeLiftClass(6, a))
			        .withFunction("reverseLift", (athlete, arguments) -> {
			        int liftNumber = arguments.get(0).asInt();
			        double attemptBoxLeft = arguments.get(1).asDouble();
			        double attemptBoxTop = arguments.get(2).asDouble();
			        handleAttemptClick(athlete, liftNumber, attemptBoxLeft, attemptBoxTop);
		        });
	}

	private void handleAttemptClick(Athlete athlete, int liftNumber, double attemptBoxLeft, double attemptBoxTop) {
		// same rule as row clicks: the passive speaker cannot open the athlete card
		if (isPassiveSpeaker()) {
			return;
		}
		Integer lift = athlete.getActualLiftOrNull(liftNumber);
		if (isLiftReversalEnabled() && lift != null && lift != 0) {
			openLiftReversalDialog(athlete, liftNumber, attemptBoxLeft, attemptBoxTop);
			return;
		}
		if (this.liftReversalDialog != null) {
			this.liftReversalDialog.close();
		}
		getCrudGrid().showUpdateForm(athlete);
	}

	/**
	 * A single-athlete correction: the change, its metadata-preserving save and the platform notification run together
	 * under the platform's FOP monitor. A failure is shown to the user with its time, to be matched with the log.
	 */
	private void saveLiftCorrection(FieldOfPlay fop, Athlete athlete, Runnable correction) {
		try {
			synchronized (fop) {
				Integer[] before = RecordsRebuild.results(athlete);
				correction.run();
				AthleteRepository.saveNoMetadata(athlete, FopAudit.clockSnapshot(fop));
				fop.fopEventPost(new FOPEvent.WeightChange(this, athlete, true));
				if (RecordsRebuild.goodLiftChanged(before, RecordsRebuild.results(athlete))) {
					RecordsRebuild.request(fop, "announcer correction for " + athlete.getShortName());
				}
			}
		} catch (RuntimeException e) {
			NotificationUtils.unexpectedError(logger, e, fop, athlete.getId());
		}
	}

	private void openLiftReversalDialog(Athlete clickedAthlete, int liftNumber, double attemptBoxLeft,
	        double attemptBoxTop) {
		FieldOfPlay fop = getFop();
		if (!isLiftReversalEnabled() || fop == null || liftNumber < 1 || liftNumber > 6) {
			return;
		}

		Athlete athlete = fop.getLiftingOrder().stream()
		        .filter(candidate -> candidate.equals(clickedAthlete))
		        .findFirst()
		        .orElse(clickedAthlete);
		Integer currentLift = athlete.getActualLiftOrNull(liftNumber);
		if (currentLift == null || currentLift == 0) {
			return;
		}
		if (this.liftReversalDialog != null) {
			this.liftReversalDialog.close();
		}
		this.selectedLiftAthleteId = athlete.getId();
		this.selectedLiftNumber = liftNumber;
		this.getCrudGrid().getGrid().getDataProvider().refreshItem(athlete);

		boolean changeToGoodLift = currentLift < 0;
		String attempt = liftNumber <= 3
		        ? Translator.translate("Snatch_number", liftNumber)
		        : Translator.translate("C_and_J_number", liftNumber - 3);

		Dialog dialog = new Dialog();
		this.liftReversalDialog = dialog;
		dialog.setModality(ModalityMode.MODELESS);
		Integer athleteStartNumber = athlete.getStartNumber();
		Span dialogStartNumber = new Span(
		        athleteStartNumber != null && athleteStartNumber > 0 ? athleteStartNumber.toString() : "\u26A0");
		dialogStartNumber.getStyle()
		        .set("margin", "0 0.5em 0 0")
		        .set("padding", "0")
		        .set("border", "2px solid var(--lumo-primary-color)")
		        .set("font-size", athleteStartNumber != null && athleteStartNumber > 0 ? "90%" : "smaller")
		        .set("width", "1.4em")
		        .set("text-align", "center")
		        .set("display", "inline-block");
		if (athleteStartNumber == null || athleteStartNumber <= 0) {
			dialogStartNumber.setTitle(Translator.translate("StartNumbersNotSet"));
		}
		Span athleteName = new Span(athlete.getDisplayAbbreviatedName());
		athleteName.getStyle().set("font-size", "var(--lumo-font-size-xl)").set("font-weight", "bold");
		HorizontalLayout athleteLine = new HorizontalLayout(dialogStartNumber, athleteName);
		athleteLine.setAlignItems(FlexComponent.Alignment.CENTER);
		athleteLine.setPadding(false);
		athleteLine.setSpacing(false);
		Span attemptName = new Span(attempt);
		attemptName.getStyle()
		        .set("width", "100%")
		        .set("margin-top", "var(--lumo-space-m)")
		        .set("color", "var(--lumo-primary-text-color)")
		        .set("font-size", "var(--lumo-font-size-xxl)")
		        .set("font-weight", "bold")
		        .set("text-align", "center");
		VerticalLayout dialogTitle = new VerticalLayout(athleteLine, attemptName);
		dialogTitle.setWidthFull();
		dialogTitle.setPadding(false);
		dialogTitle.setSpacing(false);
		dialog.getHeader().add(dialogTitle);
		dialog.setCloseOnOutsideClick(true);
		dialog.setWidth("min(24rem, calc(100vw - 2rem))");
		dialog.setLeft("calc(" + attemptBoxLeft + "px - min(24rem, calc(100vw - 2rem)))");
		dialog.setTop(attemptBoxTop + "px");

		Button cancel = new Button(Translator.translate("Cancel"), event -> dialog.close());
		Button clear = new Button(Translator.translate("Clear"), event -> {
			dialog.close();
			saveLiftCorrection(fop, athlete, () -> athlete.clearLift(liftNumber));
		});
		Button athleteCard = new Button(Translator.translate("Card"), event -> {
			dialog.close();
			getCrudGrid().showUpdateForm(athlete);
		});
		Button reverse = new Button(Translator.translate(changeToGoodLift ? "ReverseToGood" : "ReverseToBad"), event -> {
			Integer lift = athlete.getActualLiftOrNull(liftNumber);
			if (lift != null && lift != 0) {
				int correctedLift = changeToGoodLift ? Math.abs(lift) : -Math.abs(lift);
				// a manual edit: the result changes, the lift keeps the time of its decision
				saveLiftCorrection(fop, athlete,
				        () -> athlete.setActualLift(liftNumber, Integer.toString(correctedLift)));
			}
			dialog.close();
		});
		reverse.getElement().setAttribute("theme", changeToGoodLift ? "primary success" : "primary error");
		reverse.setWidthFull();
		clear.setWidth("0");
		athleteCard.setWidth("0");
		HorizontalLayout secondaryActions = new HorizontalLayout(clear, athleteCard);
		secondaryActions.setWidthFull();
		secondaryActions.setFlexGrow(1, clear, athleteCard);
		VerticalLayout actions = new VerticalLayout(reverse, secondaryActions);
		actions.setPadding(false);
		actions.setWidthFull();
		dialog.add(actions);
		dialog.getFooter().add(cancel);
		dialog.getElement().addEventListener("lift-reversal-outside-click", event -> dialog.close());
		dialog.addOpenedChangeListener(event -> {
			if (!event.isOpened() && this.liftReversalDialog == dialog) {
				this.liftReversalDialog = null;
			}
			if (!event.isOpened() && this.selectedLiftNumber != null && this.selectedLiftNumber == liftNumber
			        && athlete.getId().equals(this.selectedLiftAthleteId)) {
				this.selectedLiftAthleteId = null;
				this.selectedLiftNumber = null;
				this.getCrudGrid().getGrid().getDataProvider().refreshItem(athlete);
			}
		});
		dialog.open();
		dialog.getElement().executeJs(
		        "requestAnimationFrame(() => requestAnimationFrame(() => {"
		                + "const positionDialog = () => {"
		                + "const selectedLift = $0.querySelector('.lift-selected');"
		                + "if (!selectedLift || !this.opened) return;"
		                + "const attemptBounds = selectedLift.closest('vaadin-grid-cell-content').getBoundingClientRect();"
		                + "const overlayHost = this.$.overlay;"
		                + "const overlay = overlayHost.$.overlay;"
		                + "overlay.style.background = 'transparent';"
		                + "overlay.style.border = 'none';"
		                + "overlay.style.boxShadow = 'none';"
		                + "overlay.style.overflow = 'visible';"
		                + "const hostBounds = overlayHost.getBoundingClientRect();"
		                + "const dialogBounds = overlay.getBoundingClientRect();"
		                + "const left = Math.max(0, attemptBounds.left - dialogBounds.width - 6);"
						+ "const top = Math.max(0, Math.min(attemptBounds.top - 8, window.innerHeight - dialogBounds.height));"
		                + "overlayHost.setBounds({left: left - hostBounds.left, top: top - hostBounds.top});"
		                + "const triangleWidth = 24;"
		                + "const triangleHalfHeight = 14;"
		                + "const strokeWidth = 5;"
		                + "const pointY = Math.max(triangleHalfHeight + strokeWidth / 2,"
		                + "Math.min(dialogBounds.height - triangleHalfHeight - strokeWidth / 2,"
		                + "attemptBounds.top + attemptBounds.height / 2 - top));"
		                + "let calloutFill = overlay.querySelector(':scope > svg.lift-reversal-callout-fill');"
		                + "let calloutOutline = overlay.querySelector(':scope > svg.lift-reversal-callout-outline');"
		                + "if (!calloutFill) {"
		                + "calloutFill = document.createElementNS('http://www.w3.org/2000/svg', 'svg');"
		                + "calloutFill.classList.add('lift-reversal-callout-fill');"
		                + "calloutFill.style.cssText = 'position:absolute;inset:0;overflow:visible;pointer-events:none;z-index:0';"
		                + "calloutFill.innerHTML = '<path fill=\"var(--lumo-base-color)\"/>';"
		                + "overlay.prepend(calloutFill);"
		                + "calloutOutline = document.createElementNS('http://www.w3.org/2000/svg', 'svg');"
		                + "calloutOutline.classList.add('lift-reversal-callout-outline');"
		                + "calloutOutline.style.cssText = 'position:absolute;inset:0;overflow:visible;pointer-events:none;z-index:2';"
		                + "calloutOutline.innerHTML = '<path fill=\"none\" stroke=\"#000\" stroke-width=\"5\" stroke-linejoin=\"round\"/>';"
		                + "overlay.append(calloutOutline);"
		                + "overlayHost.$.resizerContainer.style.position = 'relative';"
		                + "overlayHost.$.resizerContainer.style.zIndex = '1';"
		                + "}"
		                + "const inset = strokeWidth / 2;"
		                + "const width = dialogBounds.width;"
		                + "const height = dialogBounds.height;"
		                + "const viewBox = `0 0 ${width + triangleWidth} ${height}`;"
		                + "const calloutPath = `M ${inset} ${inset} H ${width - inset} V ${pointY - triangleHalfHeight} ` +"
		                + "`L ${width + triangleWidth - inset} ${pointY} L ${width - inset} ${pointY + triangleHalfHeight} ` +"
		                + "`V ${height - inset} H ${inset} Z`;"
		                + "for (const callout of [calloutFill, calloutOutline]) {"
		                + "callout.setAttribute('width', width + triangleWidth);"
		                + "callout.setAttribute('height', height);"
		                + "callout.setAttribute('viewBox', viewBox);"
		                + "callout.firstElementChild.setAttribute('d', calloutPath);"
		                + "}"
		                + "};"
		                + "positionDialog();"
		                + "setTimeout(positionDialog, 150);"
		                + "const closeOnOutsidePointer = event => {"
		                + "if (!event.composedPath().includes(this.$.overlay)) {"
		                + "this.opened = false;"
		                + "this.dispatchEvent(new CustomEvent('lift-reversal-outside-click'));"
		                + "}"
		                + "};"
		                + "const removeOutsidePointerListener = event => {"
		                + "if (!event.detail.value) {"
		                + "document.removeEventListener('pointerdown', closeOnOutsidePointer, true);"
		                + "this.removeEventListener('opened-changed', removeOutsidePointerListener);"
		                + "}"
		                + "};"
		                + "document.addEventListener('pointerdown', closeOnOutsidePointer, true);"
		                + "this.addEventListener('opened-changed', removeOutsidePointerListener);"
		                + "}))",
		        this.getCrudGrid().getGrid().getElement());
	}

	protected boolean isLiftReversalEnabled() {
		return false;
	}

	private static Renderer<Athlete> createFirstNameRenderer() {
		return LitRenderer.<Athlete>of(
		        "<div class='${item.nameClass}'>${item.name}</div>")
		        .withProperty("nameClass", (a) -> computeNameClass(a))
		        .withProperty("name", Athlete::getDisplayFirstName);
	}

	private static Renderer<Athlete> createLastNameRenderer() {
		return LitRenderer.<Athlete>of(
		        "<div class='${item.nameClass}'>${item.name}</div>")
		        .withProperty("nameClass", (a) -> computeNameClass(a))
		        .withProperty("name", a -> a.getDisplayLastName().toUpperCase());
	}

	protected TimerElement breakTimerElement;
	protected Button _1min;
	protected Button _2min;
	protected H2 attempt;
	protected Button breakButton;
	protected BreakDialog breakDialog;
	protected HorizontalLayout breaks;
	protected HorizontalLayout buttons;
	private OwlcmsCrudGrid<Athlete> crudGrid;
	protected OwlcmsGridLayout crudLayout;
	protected PassiveDecisionElement decisionDisplay;
	protected HorizontalLayout decisions;
	protected Span firstName;
	protected ComboBox<Gender> genderFilter = new ComboBox<>();
	protected boolean initialBar;
	private Dialog liftReversalDialog;
	private Long selectedLiftAthleteId;
	private Integer selectedLiftNumber;
	/*
	 * Initial Bar
	 */
	protected Button introCountdownButton;
	protected H2 lastName;
	protected TextField lastNameFilter = new TextField();
	protected Location location;
	protected UI locationUI;
	protected Component reset;
	protected Button showResultsButton;
	protected Button startLiftingButton;
	protected Span startNumber;
	private Span extraTimeIndicator;
	protected Button startTimeButton;
	protected Button stopTimeButton;
	protected TimerElement timer;
	protected PassiveTimerElement passiveTimer;
	/**
	 * Top part content
	 */
	protected H4 title;
	protected FlexLayout topBar;
	protected MenuBar topBarMenu;
	protected MenuBar topBarSettings;
	// protected ComboBox<Group> this;
	protected EventBus uiEventBus;
	protected H3 warning;
	protected H2 weight;
	private OwlcmsCrudFormFactory<Athlete> athleteEditingFormFactory;
	private Athlete displayedAthlete;
	private H3 firstNameWrapper;
	/**
	 * groupFilter points to a hidden field on the crudGrid filtering row, which is slave to the group selection process. this allows us to use the filtering
	 * logic used everywhere else to change what is shown in the crudGrid.
	 *
	 * In the current implementation groupSelect is readOnly. If it is made editable, it needs to set the value on groupFilter.
	 */
	private ComboBox<Group> groupFilter = new ComboBox<>();
	private Long id;
	private boolean ignoreSwitchGroup;
	// array is used because of Java requires a final;
	private long previousStartMillis = 0L;
	private long previousStopMillis = 0L;
	/**
	 * Bottom part content
	 */
	private OwlcmsLayout routerLayout;
	private HorizontalLayout topBarLeft;
	private String topBarTitle;
	private HorizontalLayout attempts;
	protected int prevWeight;
	protected boolean summonNotificationSent;
	protected boolean deliberationNotificationSent;
	private long previousToggleMillis;
	private HorizontalLayout decisionLights;
	private String stopButtonVariant;
	ArrayList<Notification> recordNotifications;
	protected Notification stoppageAckNotification;
	protected UI currentUI;
	private final ArrayDeque<Runnable> pendingNotificationOpens = new ArrayDeque<>();
	private volatile boolean notificationTickScheduled;
	private static final long NOTIFICATION_PACING_MILLIS = 120L;

	private void addRecordNotification(Notification n) {
		recordNotifications.add(n);
	}

	/**
	 * Instantiates a new announcer content. Content is created in {@link #setParameter(BeforeEvent, String)} after URL parameters are parsed.
	 */
	public AthleteGridContent() {
		init();
		this.stopButtonVariant = FeatureSwitch.BLACK_STOP_BUTTON.isEffective() ? "contrast" : "error";
		this.breakTimerElement = new BreakTimerElement(this.getTopBarTitle() + "_" + this.id);
		this.recordNotifications = new ArrayList<>();
	}

	public boolean isPassiveSpeaker() {
		return false;
	}

	protected boolean hasAthleteTimerControl() {
		return !isPassiveSpeaker() && AccessUi.hasPermission(getPrincipal(), Permission.ATHLETE_TIMER, getFop());
	}

	protected boolean hasBreakTimerControl() {
		return !isPassiveSpeaker() && AccessUi.hasPermission(getPrincipal(), Permission.BREAK_TIMER, getFop());
	}

	protected boolean hasDecisionButtonsControl() {
		return !isPassiveSpeaker() && AccessUi.hasPermission(getPrincipal(), Permission.DECISION_BUTTONS, getFop());
	}

	/**
	 * @see org.vaadin.crudui.crud.CrudListener#add(java.lang.Object)
	 */
	@Override
	public Athlete add(Athlete athlete) {
		return getAthleteEditingFormFactory().add(athlete);
	}

	@Override
	public void addDialogContent(Component page, VerticalLayout vl) {
	}

	public void busyBreakButton() {
		if (this.breakButton == null) {
			// logger.trace("breakButton is null\n{}", LoggerUtils. stackTrace());
			return;
		}
		this.breakButton.getElement().setAttribute("theme", "primary error");
		// breakButton.setText(Translator.translate("BreakButton.Paused"));
		this.fop = this.getFop();
		// OwlcmsSession.withFop(fop -> {
		IBreakTimer breakTimer = this.fop.getBreakTimer();
		if (!breakTimer.isIndefinite()) {
			BreakTimerElement bte = (BreakTimerElement) getBreakTimerElement();
			bte.setFop(this.fop);
			bte.syncWithFopTimer(this.fop);
			bte.setParent(this.getClass().getSimpleName() + "_" + this.id);
			this.breakButton.setIcon(bte);
			this.breakButton.setIconAfterText(true);
		}

		if (this.fop.getCeremonyType() != null) {
			this.breakButton.setText(Translator.translate("CeremonyType." + this.fop.getCeremonyType()));
		} else {
			BreakType breakType = this.fop.getBreakType();
			if (breakType != null) {
				this.breakButton.setText(breakButtonLabel(breakType, this.fop) + "\u00a0\u00a0");
			} else {
				// break done. the button will be hidden in a subsequent step.
				this.breakButton.setText(Translator.translate("BreakButton.Paused") + "\u00a0\u00a0");
			}
		}
		// });

	}

	public void clearVerticalMargins(HasStyle styleable) {
		styleable.getStyle().set("margin-top", "0").set("margin-bottom", "0");
	}

	/**
	 * @see app.owlcms.nui.shared.IAthleteEditing#closeDialog()
	 */
	@Override
	public void closeDialog() {
		this.crudLayout.hideForm();
		this.getCrudGrid().getGrid().asSingleSelect().clear();
	}

	@Override
	public void setDialogCloseOnOutsideClick(boolean closeOnOutsideClick) {
		this.crudLayout.setDialogCloseOnOutsideClick(closeOnOutsideClick);
	}

	@Override
	public void setDialogCloseAction(Runnable closeAction) {
		this.crudLayout.setDialogCloseAction(closeAction);
	}

	/**
	 * Used by the TimeKeeper and TechnicalController classes that abusively inherit from this class (they don't actually have a grid)
	 *
	 * @see app.owlcms.nui.shared.AthleteGridContent#createTopBar()
	 */
	@Override
	public FlexLayout createMenuArea() {
		this.topBar = new FlexLayout();
		this.topBar.setClassName("athleteGridTopBar");
		this.initialBar = false;

		HorizontalLayout topBarLeft = createTopBarLeft();

		this.lastName = new H2();
		this.lastName.setText("\u2013");
		this.lastName.getStyle().set("margin", "0px 0px 0px 0px");

		setFirstNameWrapper(new H3(""));
		getFirstNameWrapper().getStyle().set("margin", "0px 0px 0px 0px");
		this.firstName = new Span("");
		this.firstName.getStyle().set("margin", "0px 0px 0px 0px");
		this.startNumber = new Span("");
		Style style = this.startNumber.getStyle();
		style.set("margin", "0px 0px 0px 1em");
		style.set("padding", "0px 0px 0px 0px");
		style.set("border", "2px solid var(--lumo-primary-color)");
		style.set("font-size", "90%");
		style.set("width", "1.4em");
		style.set("text-align", "center");
		style.set("display", "inline-block");
		this.startNumber.setVisible(false);
		getFirstNameWrapper().add(this.firstName, this.startNumber);
		Div fullName = new Div(this.lastName, getFirstNameWrapper());
		fullName.getElement().setAttribute("data-testid", "current-athlete-name");

		this.attempt = new H2();
		this.attempt.getElement().setAttribute("data-testid", "current-athlete-attempt");
		this.weight = new H2();
		this.weight.setText("");
		H1 time = new H1(createPassiveAthleteTimer());
		clearVerticalMargins(this.attempt);
		clearVerticalMargins(time);
		clearVerticalMargins(this.weight);

		this.buttons = announcerButtons(this.topBar);
		this.breaks = breakButtons(this.topBar);
		this.decisions = decisionButtons(this.topBar);
		this.decisions.setAlignItems(FlexComponent.Alignment.BASELINE);

		this.topBar.setSizeFull();
		this.topBar.add(topBarLeft, fullName, this.attempt, this.weight, time);
		if (this.buttons != null) {
			this.topBar.add(this.buttons);
		}
		if (this.breaks != null) {
			this.topBar.add(this.breaks);
		}
		if (this.decisions != null) {
			this.topBar.add(this.decisions);
		}

		this.topBar.setJustifyContentMode(FlexComponent.JustifyContentMode.AROUND);
		this.topBar.setAlignItems(FlexComponent.Alignment.CENTER);
		this.topBar.setAlignSelf(Alignment.CENTER, this.attempt, this.weight, time);
		this.topBar.setFlexGrow(0.5, fullName);
		this.topBar.setFlexGrow(0.2, topBarLeft);
		return this.topBar;
	}

	public HorizontalLayout createTopBarLeft() {
		setTopBarLeft(new HorizontalLayout());
		fillTopBarLeft();
		return getTopBarLeft();
	}

	/**
	 * Delegate to the form factory which actually implements deletion
	 *
	 * @see org.vaadin.crudui.crud.CrudListener#delete(java.lang.Object)
	 */
	@Override
	public void delete(Athlete notUsed) {
		getAthleteEditingFormFactory().delete(notUsed);
	}

	/**
	 * @see app.owlcms.uievents.BreakDisplay#doBreak(app.owlcms.uievents.UIEvent)
	 */
	@Override
	public void doBreak(UIEvent event) {
		if (event instanceof UIEvent.BreakStarted) {
			UIEvent.BreakStarted e = (UIEvent.BreakStarted) event;
			if (this.breakButton != null) {
				String label = breakButtonLabel(e.getBreakType(), e.getFop());
				this.getUI().get().access(() -> this.breakButton.setText(label + "\u00a0\u00a0"));
			}
		}

	}

	/**
	 * @return true during a JURY.Summon break: its own notification already says that the referees are called
	 */
	protected boolean isSummonBreak() {
		FieldOfPlay fop = getFop();
		return fop != null && fop.isSummonBreak();
	}

	private String breakButtonLabel(BreakType breakType, FieldOfPlay breakFop) {
		if (breakType == BreakType.JURY && breakFop != null && breakFop.isSummonBreak()) {
			return Translator.translate(ReviewLabels.JURY_DISCUSSION);
		}
		if (breakType == BreakType.JURY && breakFop != null && breakFop.isPanelReview()) {
			return Translator.translate("JuryKeypad.AdjudicationPanel");
		}
		return Translator.translate("BreakType." + breakType);
	}

	/**
	 * @see app.owlcms.uievents.BreakDisplay#doCeremony(app.owlcms.uievents.UIEvent.CeremonyStarted)
	 */
	@Override
	public void doCeremony(UIEvent.CeremonyStarted e) {
		if (this.breakButton != null) {
			this.getUI().get().access(() -> this.breakButton.setText(Translator.translate("CeremonyType." + e.getCeremonyType()) + "\u00a0\u00a0"));
		}
	}

	/**
	 * Get the content of the crudGrid. Invoked by refreshGrid.
	 *
	 * @see org.vaadin.crudui.crud.CrudListener#findAll()
	 */
	@Override
	public Collection<Athlete> findAll() {
		FieldOfPlay fop = getFop();
		if (fop != null) {
			logger.trace("{}findAll {} {}", FieldOfPlay.getLoggingName(fop),
			        fop.getGroup() == null ? null : fop.getGroup().getName(),
			        LoggerUtils.whereFrom());
			final String filterValue;
			if (this.lastNameFilter.getValue() != null) {
				filterValue = this.lastNameFilter.getValue().toLowerCase();
				return fop.getDisplayOrder().stream().filter(a -> a.lastNameStartsWith(filterValue))
				        .collect(Collectors.toList());
			} else {
				return fop.getDisplayOrder();
			}
		} else {
			// no field of play, no group, empty list
			logger.debug("findAll fop==null");
			return ImmutableList.of();
		}
	}

	@Override
	public Dialog getDialog() {
		return null;
	}

	@Override
	public OwlcmsCrudGrid<?> getEditingGrid() {
		return this.getCrudGrid();
	}

	public H3 getFirstNameWrapper() {
		return this.firstNameWrapper;
	}

	// @Override
	// public void setHeaderContent() {
	// routerLayout.setMenuTitle(getPageTitle());
	// routerLayout.setMenuArea(createMenuArea());
	// routerLayout.showLocaleDropdown(false);
	// routerLayout.setDrawerOpened(false);
	// routerLayout.updateHeader(false);
	// }

	/**
	 * @return the groupFilter
	 */
	public ComboBox<Group> getGroupFilter() {
		return this.groupFilter;
	}

	@Override
	public OwlcmsLayout getRouterLayout() {
		return this.routerLayout;
	}

	public boolean isIgnoreSwitchGroup() {
		return this.ignoreSwitchGroup;
	}

	@Override
	public boolean isShowInitialDialog() {
		return false;
	}

	@Override
	public boolean isVideo() {
		return false;
	}

	public void quietBreakButton(String caption) {
		if (this.breakButton == null) {
			return;
		}
		if (caption != null) {
			this.breakButton.getElement().setAttribute("theme", "secondary error");
			this.breakButton.setText(caption);
			this.breakButton.getElement().setAttribute("title", caption);
		} else {
			this.breakButton.getElement().setAttribute("theme", "secondary error icon");
			this.breakButton.getElement().setAttribute("title", Translator.translate("BreakButton.ToStartCaption"));
		}

	}

	/**
	 * @see app.owlcms.apputils.queryparameters.DisplayParameters#readParams(com.vaadin.flow.router.Location, java.util.Map)
	 */
	@Override
	public Map<String, List<String>> readParams(Location location,
	        Map<String, List<String>> parametersMap) {
		// handle FOP and Group by calling superclass
		Map<String, List<String>> params = SoundParametersReader.super.readParams(location, parametersMap);

		List<String> silentParams = params.get(SILENT);
		// silent is the default. silent=false will cause sound
		boolean silentMode = silentParams == null || silentParams.isEmpty()
		        || silentParams.get(0).toLowerCase().equals("true");
		switchSoundMode(silentMode, false);
		updateParam(params, SILENT, !isSilenced() ? "false" : null);
		setUrlParameterMap(params);
		return params;
	}

	@Override
	public void setDialog(Dialog nDialog) {
	}

	@Override
	public void setDialogTimer(Timer timer) {
	}

	public void setFirstNameWrapper(H3 firstNameWrapper) {
		this.firstNameWrapper = firstNameWrapper;
	}

	public void setIgnoreSwitchGroup(boolean b) {
		this.ignoreSwitchGroup = b;
	}

	/**
	 * Process URL parameters, including query parameters
	 *
	 * @see app.owlcms.apputils.queryparameters.FOPParameters#setParameter(com.vaadin.flow.router.BeforeEvent, java.lang.String)
	 */
	@Override
	public void setParameter(BeforeEvent event, @OptionalParameter String parameter) {
		logger.debug("AthleteGridContent parsing URL");
		SoundParametersReader.super.setParameter(event, parameter);
		setLocation(event.getLocation());
		setLocationUI(event.getUI());
	}

	/**
	 * @see app.owlcms.nui.shared.OwlcmsLayoutAware#setRouterLayout(app.owlcms.nui.shared.OwlcmsLayout)
	 */
	@Override
	public void setRouterLayout(OwlcmsLayout routerLayout) {
		this.routerLayout = routerLayout;
	}

	@Override
	public void setShowInitialDialog(boolean b) {
	}

	@Override
	public void setVideo(boolean b) {
	}

	@Subscribe
	public void slaveBreakDone(UIEvent.BreakDone e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			logger.debug("stopping break");
			syncWithFop(true, e.getFop());
		});
	}

	@Subscribe
	public void slaveBreakStart(UIEvent.BreakStarted e) {
		this.summonNotificationSent = false;
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			if (e.isDisplayToggle() && e.getBreakType() != BreakType.TEST_BUTTONS) {
				logger.debug("{} ignoring switch to break", this.getClass().getSimpleName());
				return;
			}
			syncWithFop(true, e.getFop());
			clearRecordNotifications();
		});

	}

	@Subscribe
	public void slaveBroadcast(UIEvent.Broadcast e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			Icon close = VaadinIcon.CLOSE_CIRCLE_O.create();
			close.getStyle().set("margin-left", "2em");
			close.setSize("4em");
			Notification notification = new Notification();
			NativeLabel label = new NativeLabel();
			label.getElement().setProperty("innerHTML", Translator.translate(e.getMessage()));
			HorizontalLayout content = new HorizontalLayout(label, close);
			notification.add(content);
			notification.addThemeVariants(NotificationVariant.LUMO_ERROR);
			notification.setDuration(-1);
			close.addClickListener(event -> notification.close());
			notification.setPosition(Position.MIDDLE);
			notification.open();
		});
	}

	@Subscribe
	public void slaveCeremonyDone(UIEvent.CeremonyDone e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			syncWithFop(true, e.getFop());
		});
	}

	@Subscribe
	public void slaveCeremonyStarted(UIEvent.CeremonyStarted e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			clearRecordNotifications();
			doCeremony(e);
		});
	}

	@Subscribe
	public void slaveDecision(UIEvent.Decision e) {
		Athlete athlete = e.getAthlete();
		UIEventProcessor.uiAccess(this.topBar, this.uiEventBus, e, () -> {
			passiveDecisionShow(e);
			clearRecordNotifications();
			warnOthersIfCurrent(e, athlete, e.getFop());
		});
	}

	@Subscribe
	public void slaveDecisionReset(UIEvent.DecisionReset e) {
		UIEventProcessor.uiAccess(this.topBar, this.uiEventBus, e, () -> passiveDecisionReset(e.getFop()));
	}

	@Subscribe
	public void slaveRefereeUpdate(UIEvent.RefereeUpdate e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> passiveLiveDecisionShow(e));
	}

	private synchronized void clearRecordNotifications() {
		for (Notification n : recordNotifications) {
			n.close();
		}
		recordNotifications.clear();
	}

	@Subscribe
	public void slaveGroupDone(UIEvent.GroupDone e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
		UIEventProcessor.uiAccess(this.topBar, this.uiEventBus, e, () -> {
			// doUpdateTopBar(fop.getCurAthlete(), 0);
			getRouterLayout().setMenuArea(createInitialBar());
			syncWithFop(true, e.getFop());
			clearRecordNotifications();
		});
	}

	@Subscribe
	public void slaveJuryVotesPending(UIEvent.JuryVotesPending e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			FieldOfPlay fop = e.getFop();
			if (!e.isPending()) {
				closeJuryVotesPendingDialog();
				String roleKey = clockStarterRoleKey(e.getClockStartedBy());
				if (roleKey != null && e.getOrigin() != getOrigin()) {
					doNotification(Translator.translate("JuryNotification.ClockStartedBy", Translator.translate(roleKey)),
					        "warning", "juryVotesPending");
				}
				return;
			}
			if (!fop.isJuryVotesAwaited()) {
				// a late "pending" notice must not reopen a dialog after the jury votes have stopped being awaited
				closeJuryVotesPendingDialog();
				return;
			}
			if (!isClockStartDecider()) {
				doNotification(Translator.translate("JuryNotification.ClockStartPending"), "warning",
				        "juryVotesPending");
				return;
			}
			if (this.juryVotesPendingDialog != null && this.juryVotesPendingDialog.isOpened()) {
				return;
			}
			this.juryVotesPendingDialog = new ConfirmationDialog(
			        Translator.translate("JuryNotification.JuryVotesPendingTitle"),
			        Translator.translate("JuryNotification.JuryVotesPendingText"),
			        Translator.translate("JuryNotification.StartClockAnyway"),
			        null, null,
			        () -> {
				        // the jury may have finished in the meantime; a normal start is then enough
				        if (fop.isJuryVotesAwaited()) {
					        fop.fopEventPost(new FOPEvent.TimeStarted(this, true));
				        }
			        });
			this.juryVotesPendingDialog.open();
		});
	}

	/**
	 * @return true if this console decides whether the clock may start while the jury has not finished voting on the
	 *         previous lift: the Timekeeper, which owns the athlete clock, and the consoles to which the clock is
	 *         delegated (active Speaker, Competition Supervisor). Consoles without athlete clock control never decide.
	 */
	protected boolean isClockStartDecider() {
		return false;
	}

	/** @return the translation key of the role that started the clock without the missing jury votes, or null */
	private static String clockStarterRoleKey(String station) {
		if (station == null) {
			return null;
		}
		return switch (station) {
			case "TIMEKEEPER" -> "Timekeeper";
			case "ANNOUNCER" -> "Announcer";
			case "SUPERVISOR" -> "CompetitionDirector";
			default -> null;
		};
	}

	private void closeJuryVotesPendingDialog() {
		if (this.juryVotesPendingDialog != null) {
			this.juryVotesPendingDialog.close();
			this.juryVotesPendingDialog = null;
		}
	}

	/**
	 * @return the notification text for a GOOD_LIFT / BAD_LIFT jury notification: result, reason for a No Lift, and
	 *         "Jury Chair Entered Decision" (no complete vote) or "Jury Chair Decision Against the Vote"
	 */
	protected String juryVerdictText(UIEvent.JuryNotification e) {
		String statusKey = e.getReversalStatusKey();
		String reversalText = statusKey != null ? Translator.translate(statusKey) : "";
		int previousAttemptNo = e.getAthlete().getAttemptsDone() - 1;
		boolean good = e.getDeliberationEventType() == JuryDeliberationEventType.GOOD_LIFT;
		String text = Translator.translate(good ? "JuryNotification.GoodLift" : "JuryNotification.BadLift",
		        reversalText, e.getAthlete().getDisplayFullName(), previousAttemptNo % 3 + 1);
		String reason = JuryRejectionReasons.label(e.getReasonCode());
		if (reason != null) {
			text = text + " \u2014 " + reason;
		}
		if (e.isAgainstVote()) {
			text = text + " \u2014 " + Translator.translate("JuryNotification.DecisionAgainstVote");
		} else if (e.isChairEntered()) {
			text = text + " \u2014 " + Translator.translate("JuryNotification.ChairEnteredDecision");
		}
		return text;
	}

	@Subscribe
	public void slaveJuryNotification(UIEvent.JuryNotification e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			JuryDeliberationEventType et = e.getDeliberationEventType();
			if (e.isWaitForAnnouncer()) {
				return;
			}
			String text = "";
			String style = "warning";

			// logger.debug("slaveJuryNotification {} {} {}", et,
			// e.getDeliberationEventType(), e.getTrace());
			switch (et) {
				case CALL_REFEREES:
					text = Translator.translate("JuryNotification." + et.name());
					if (!this.summonNotificationSent && !isSummonBreak()) {
						doNotification(text, style, "jury[" + et.name() + "]");
					}
					this.summonNotificationSent = true;
					return;
				case START_DELIBERATION:
					if (e.isRelabel()) {
						// the break keeps its type: the button takes the new label
						busyBreakButton();
					}
					text = Translator.translate(e.getDeliberationStartedKey());
					if (!this.deliberationNotificationSent) {
						doNotification(text, style, "jury[" + et.name() + "]");
					}
					// JURY.Summon is not a deliberation: a deliberation that follows is announced
					if (!e.isSummonBreak()) {
						this.deliberationNotificationSent = true;
					}
					return;
				case CHALLENGE:
					text = Translator.translate("JuryNotification." + et.name());
					if (!this.deliberationNotificationSent) {
						doNotification(text, style, "jury[" + et.name() + "]");
					}
					this.deliberationNotificationSent = true;
					return;
				case END_CALL_REFEREES:
				case END_DELIBERATION:
				case END_TECHNICAL_PAUSE:
				case END_CHALLENGE:
					text = Translator.translate("JuryNotification." + et.name());
					break;
				case BAD_LIFT:
					text = juryVerdictText(e);
					style = "primary error";
					break;
				case CALL_TECHNICAL_CONTROLLER:
					text = Translator.translate("JuryNotification.CallTechnicalController");
					break;
				case GOOD_LIFT:
					text = juryVerdictText(e);
					style = "primary success";
					break;
				case LOADING_ERROR:
					text = Translator.translate("JuryNotification.LoadingError");
					break;
				case END_JURY_BREAK:
					this.summonNotificationSent = false;
					this.deliberationNotificationSent = false;
					text = Translator.translate("JuryNotification.END_JURY_BREAK");
					break;
				case TECHNICAL_PAUSE:
					text = Translator.translate("BreakType.TECHNICAL");
					break;
				case MARSHALL:
					text = Translator.translate("BreakType.MARSHAL");
					break;
				default:
					break;
			}
			doNotification(text, style, "jury[" + et.name() + "]");
		});
	}

	@Subscribe
	public void slaveNotification(UIEvent.Notification e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			Notification n = e.doNotification();
			String notifString = e.getNotificationString();
			if (notifString != null && notifString.equals("RuleViolation.StartingWeightCurrent")) {
				if (this.missingKgNotification != null) {
					this.missingKgNotification.close();
				}
				this.missingKgNotification = n;
			}
		});
	}

	@Subscribe
	public void slaveRecordNotification(UIEvent.RecordNotification e) {
		if (this instanceof MarshallContent) {
			return;
		}
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			Notification n = e.doNotification();
			if (!e.isNewRecord()) {
				addRecordNotification(n);
			}
		});
	}

	@Subscribe
	public void slaveSetTimer(UIEvent.SetTime e) {
		// we use stop because it is present on most screens; either button ok for
		// locking
		if (this.stopTimeButton == null) {
			return;
		}
		UIEventProcessor.uiAccessIgnoreIfSelfOrigin(this.stopTimeButton, this.uiEventBus, e, this.getOrigin(), () -> {
			buttonsTimeStopped();
			passiveTimerDisplay(e.getTimeRemaining());
		});
	}

	@Subscribe
	public void slaveStartLifting(UIEvent.StartLifting e) {
		notifications.clear();
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			logger.trace("starting lifting");
			syncWithFop(true, e.getFop());
			clearRecordNotifications();
			this.summonNotificationSent = false;
			this.deliberationNotificationSent = false;
		});
	}

	@Subscribe
	public void slaveStartTimer(UIEvent.StartTime e) {
		// we use stop because it is present on most screens; either button ok for
		// locking
		notifications.clear();
		if (this.stopTimeButton == null) {
			return;
		}
		UIEventProcessor.uiAccessIgnoreIfSelfOrigin(this.stopTimeButton, this.uiEventBus, e, this.getOrigin(), () -> {
			passiveDecisionReset(e.getFop());
			buttonsTimeStarted();
			passiveTimerStart(e.getTimeRemaining(), e.getStart(), e.isServerSound());
		});
	}

	@Subscribe
	public void slaveStopTimer(UIEvent.StopTime e) {
		notifications.clear();
		// we use stop because it is present on most screens; either button ok for
		// locking
		if (this.stopTimeButton == null) {
			return;
		}
		UIEventProcessor.uiAccessIgnoreIfSelfOrigin(this.stopTimeButton, this.uiEventBus, e, this.getOrigin(), () -> {
			buttonsTimeStopped();
			passiveTimerPause(e.getTimeRemaining());
		});
	}

	@Subscribe
	public void slaveSwitchGroup(UIEvent.SwitchGroup e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			syncWithFop(true, e.getFop());
			clearRecordNotifications();
			updateURLLocation(getLocationUI(), getLocation(), e.getGroup());
		});
	}

	@Subscribe
	public void slaveUpdateAnnouncerBar(UIEvent.LiftingOrderUpdated e) {
		Athlete athlete = e.getAthlete();
		var fop = e.getFop();
		UIEventProcessor.uiAccess(this.topBar, this.uiEventBus, e, () -> {
			clearRecordNotifications();
			if (this.missingKgNotification != null && athlete != null && athlete.startingTotalDelta() <= 0) {
				this.missingKgNotification.close();
				this.missingKgNotification = null;
			}
			warnOthersIfCurrent(e, athlete, fop);
			doUpdateTopBar(athlete, e.getTimeAllowed());
			if (e.isTimerStateValid()) {
				passiveTimerApplyState(e.isTimerShouldRun(), e.getTimerMillisRemaining());
			}
		});
	}

	@Subscribe
	public void slaveExtraTimeChanged(UIEvent.ExtraTimeChanged e) {
		Athlete current = getFop() != null ? getFop().getCurAthlete() : null;
		if (current == null || e.getAthleteId() == null || !e.getAthleteId().equals(current.getId())) {
			return;
		}
		UIEventProcessor.uiAccess(this.topBar, this.uiEventBus, e, () -> {
			updateResetButtons(current);
			updateExtraTimeIndicator(current);
		});
	}

	@Subscribe
	public void slaveUpdateGrid(UIEvent.Decision e) {
		if (this.getCrudGrid() == null) {
			return;
		}
		logger.debug("{} {}", e.getOrigin(), LoggerUtils.whereFrom());
		UIEventProcessor.uiAccess(this.getCrudGrid(), this.uiEventBus, e, () -> {
			this.getCrudGrid().refreshGrid();
			traceAnnouncerGridClientRender("grid decision");
		});
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see app.owlcms.nui.group.UIEventProcessor#updateGrid(app.owlcms.fieldofplay. UIEvent.LiftingOrderUpdated)
	 */
	@Subscribe
	public void slaveUpdateGrid(UIEvent.LiftingOrderUpdated e) {
		if (this.getCrudGrid() == null) {
			return;
		}
		logger.debug("{} {}", e.getOrigin(), LoggerUtils.whereFrom());
		UIEventProcessor.uiAccess(this.getCrudGrid(), this.uiEventBus, e, () -> {
			this.getCrudGrid().refreshGrid();
			traceAnnouncerGridClientRender("grid liftingOrder");
		});
	}

	/**
	 * Update button and validation logic is in form factory
	 *
	 * @see org.vaadin.crudui.crud.CrudListener#update(java.lang.Object)
	 */
	@Override
	public Athlete update(Athlete notUsed) {
		return this.athleteEditingFormFactory.update(notUsed);
	}

	protected abstract HorizontalLayout announcerButtons(FlexLayout topBar2);

	/**
	 * @see app.owlcms.nui.shared.AthleteGridContent#breakButtons(com.vaadin.flow.component.orderedlayout.FlexLayout)
	 */
	protected HorizontalLayout breakButtons(FlexLayout announcerBar) {
		this.breakButton = new Button(Translator.translateOrElseEmpty("Pause"), new Icon(VaadinIcon.TIMER), (e) -> {
			if (!hasBreakTimerControl()) {
				return;
			}
			FieldOfPlay fop = getFop();
			if (fop != null) {
				Athlete curAthlete = fop.getCurAthlete();
				List<Athlete> order = fop.getLiftingOrder();
				BreakType bt;
				FOPState fopState = fop.getState();
				CountdownType ct;
				if (curAthlete == null) {
					bt = BreakType.BEFORE_INTRODUCTION;
					ct = CountdownType.TARGET;
				} else if (curAthlete.getAttemptsDone() == 3 && AthleteSorter.countLiftsDone(order) == 0
				        && fopState != FOPState.TIME_RUNNING) {
					bt = BreakType.FIRST_CJ;
					ct = CountdownType.DURATION;
				} else {
					if (this instanceof MarshallContent) {
						bt = BreakType.MARSHAL;
					} else {
						bt = BreakType.TECHNICAL;
					}
					ct = CountdownType.INDEFINITE;

				}
				// logger.debug("requesting breaktype {}", bt);
				this.breakDialog = new BreakDialog(getPrincipal(), getFop(), bt, ct, null, this);
				this.breakDialog.open();
			}
		});
		return layoutBreakButtons();
	}

	protected void buttonsTimeStarted() {
		if (this.startTimeButton != null) {
			this.startTimeButton.getElement().setAttribute("theme", "secondary icon");
		}
		if (this.stopTimeButton != null) {
			this.stopTimeButton.getElement().setAttribute("theme", "primary " + this.stopButtonVariant + " icon");
		}
	}

	protected void buttonsTimeStopped() {
		if (this.startTimeButton != null) {
			this.startTimeButton.getElement().setAttribute("theme", "primary success icon");
		}
		if (this.stopTimeButton != null) {
			this.stopTimeButton.getElement().setAttribute("theme", "secondary icon");
		}
	}

	protected void create1MinButton() {
		this._1min = new Button(formatDuration(ClockAllocation.shortClockMillis(false)), (e) -> do1Minute());
		this._1min.getElement().setAttribute("theme", "icon");
	}

	protected void create2MinButton() {
		this._2min = new Button(formatDuration(ClockAllocation.longClockMillis(false)), (e) -> do2Minutes());
		this._2min.getElement().setAttribute("theme", "icon");
	}

	protected void updateResetButtons(Athlete athlete) {
		boolean extraTime = athlete != null && athlete.isExtraTime();
		styleResetButton(this._1min, ClockAllocation.shortClockMillis(extraTime), extraTime);
		styleResetButton(this._2min, ClockAllocation.longClockMillis(extraTime), extraTime);
	}

	// same black-on-yellow warning look as the athlete card "Accept Change" button
	private static void styleResetButton(Button button, int millis, boolean extraTime) {
		if (button == null) {
			return;
		}
		button.setText(formatDuration(millis));
		if (extraTime) {
			button.getElement().setAttribute("theme", "primary contrast icon");
			button.getStyle().set("background-color", "#FFC107");
			button.getStyle().set("color", "#000000");
		} else {
			button.getElement().setAttribute("theme", "icon");
			button.getStyle().remove("background-color");
			button.getStyle().remove("color");
		}
	}

	private static String formatDuration(int millis) {
		int totalSeconds = millis / 1000;
		return String.format("%d:%02d", totalSeconds / 60, totalSeconds % 60);
	}

	/**
	 * Gets the crudGrid.
	 *
	 * @param crudFormFactory
	 *
	 * @return the crudGrid crudGrid
	 */
	protected AthleteCrudGrid createCrudGrid(OwlcmsCrudFormFactory<Athlete> crudFormFactory) {
		Grid<Athlete> grid = new Grid<>(Athlete.class, false);
		grid.getThemeNames().add("row-stripes");
		grid.getThemeNames().add("compact");
		grid.addColumn("startNumber").setHeader(Translator.translate("StartNumber")).setTextAlign(ColumnTextAlign.CENTER);
		grid.addColumn(
		        createLastNameRenderer()).setHeader(Translator.translate("LastName"));
		grid.addColumn(
		        createFirstNameRenderer()).setHeader(Translator.translate("FirstName"));
		grid.addColumn("team").setHeader(Translator.translate("Team"));
		grid.addColumn("category").setHeader(Translator.translate("Category")).setTextAlign(ColumnTextAlign.CENTER);
		grid.addColumn(createAttemptsRenderer()).setHeader(Translator.translate("AthleteGrid.Attempts"))
		        .setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(
		        a -> (a.getTotal() > 0 ? a.getTotal() : "-")).setHeader(Translator.translate("Total"))
		        .setTextAlign(ColumnTextAlign.CENTER);
		grid.addColumn((a) -> formatAttemptNumber(a), "attemptsDone").setHeader(Translator.translate("Attempt"));
		grid.setPartNameGenerator(athlete -> {
			FieldOfPlay fop2 = getFop();
			if (fop2 == null) {
				return null;
			}
			Athlete prevAthlete = fop2.getPreviousAthlete();
			Athlete curAthlete = fop2.getCurAthlete();
			Athlete nextAthlete = fop2.getNextAthlete();
			// logger.trace("prevAthlete = {} curAthlete = {}", prevAthlete != null ? prevAthlete.getId() : "-", athlete.getId());
			if (prevAthlete != null && athlete.getId().equals(prevAthlete.getId())) {
				// logger.debug("previous = {}",athlete.getShortName());
				return "isPreviousAthlete";
			} else if (curAthlete != null && athlete.getId().equals(curAthlete.getId()) && !(athlete.getAttemptsDone() >= 6)) {
				// logger.debug("cur = {}",athlete.getShortName());
				return "isCurrentAthlete";
			} else if (nextAthlete != null && athlete.getId().equals(nextAthlete.getId()) && !(athlete.getAttemptsDone() >= 6)) {
				// logger.debug("next = {}",athlete.getShortName());
				return "isNextAthlete";
			}
			return null;
		});

		this.crudLayout = new OwlcmsGridLayout(Athlete.class);
		AthleteCrudGrid crudGrid = new AthleteCrudGrid(Athlete.class, this.crudLayout, crudFormFactory, grid) {
			@Override
			protected void initToolbar() {
				Component reset = createReset();
				if (reset != null) {
					this.crudLayout.addToolbarComponent(reset);
				}
			}

			@Override
			protected void updateButtons() {
			}
		};

		crudGrid.setCrudListener(this);
		crudGrid.setClickRowToUpdate(!isPassiveSpeaker());
		this.crudLayout.addToolbarComponent(getGroupFilter());

		return crudGrid;
	}

	protected void createDecisionLights() {
		this.decisionDisplay = new PassiveDecisionElement();
		passiveDecisionReset(getFop());
		this.decisionDisplay.setDisplaySize("small");
		// Icon silenceIcon = AvIcons.MIC_OFF.create();
		this.setDecisionLights(new HorizontalLayout(this.decisionDisplay));
		this.getDecisionLights().addClassName("announcerLeft");
		this.getDecisionLights().setWidth("12em");
		this.getDecisionLights().getStyle().set("line-height", "2em");
		this.decisionDisplay.getStyle().set("width", "9em");
		// Set small size for top bar decision display
		this.decisionDisplay.getStyle().set("--attemptFontSize", "1.2em");
		this.decisionDisplay.getStyle().set("--soloDecisionSize", "1.8em");
	}

	/**
	 * Define the form used to edit a given athlete.
	 *
	 * @return the form factory that will create the actual form on demand
	 */
	protected OwlcmsCrudFormFactory<Athlete> createFormFactory() {
		return new AthleteCardFormFactory(getPrincipal(), this, Athlete.class, this);
	}

	protected FlexLayout createInitialBar() {
		// logger.debug("{} {} creating top bar {}", this.getClass().getSimpleName(),
		// LoggerUtils.whereFrom());
		this.topBar = new FlexLayout();
		this.initialBar = true;

		createTopBarGroupSelect();
		HorizontalLayout topBarLeft = createTopBarLeft();

		this.warning = new H3();
		this.warning.getStyle().set("margin-top", "0");
		this.warning.getStyle().set("margin-bottom", "0");

		this.topBar.removeAll();
		this.topBar.setSizeFull();
		this.topBar.add(topBarLeft, this.warning);

		this.topBar.setJustifyContentMode(FlexComponent.JustifyContentMode.START);
		this.topBar.setAlignItems(FlexComponent.Alignment.CENTER);
		this.topBar.setFlexGrow(0.0, topBarLeft);
		return this.topBar;
	}

	protected Component createReset() {
		return null;
	}

	protected void createStartTimeButton() {
		this.startTimeButton = new Button(new Icon(VaadinIcon.PLAY));
		this.startTimeButton.addClickListener(e -> doStartTime());
		this.startTimeButton.getElement().setAttribute("theme", "primary success icon");
	}

	protected void createStopTimeButton() {
		this.stopTimeButton = new Button(new Icon(VaadinIcon.PAUSE));
		this.stopTimeButton.addClickListener(e -> doStopTime());
		this.stopTimeButton.getElement().setAttribute("theme", "secondary icon");
	}

	protected FlexLayout createTopBar() {

		this.topBar = new FlexLayout();
		this.topBar.setClassName("athleteGridTopBar");
		this.initialBar = false;

		HorizontalLayout topBarLeft = createTopBarLeft();

		this.lastName = new H2();
		this.lastName.setText("\u2013");
		this.lastName.getStyle().set("margin", "0px 0px 0px 0px");

		setFirstNameWrapper(new H3(""));
		getFirstNameWrapper().getStyle().set("margin", "0px 0px 0px 0px");
		this.firstName = new Span("");
		this.firstName.getStyle().set("margin", "0px 0px 0px 0px");
		this.startNumber = new Span("");
		Style style = this.startNumber.getStyle();
		style.set("margin", "0px 0px 0px 1em");
		style.set("padding", "0px 0px 0px 0px");
		style.set("border", "2px solid var(--lumo-primary-color)");
		style.set("font-size", "90%");
		style.set("width", "1.4em");
		style.set("text-align", "center");
		style.set("display", "inline-block");
		this.startNumber.setVisible(false);
		getFirstNameWrapper().add(this.firstName, this.startNumber);
		Div fullName = new Div(this.lastName, getFirstNameWrapper());
		fullName.getElement().setAttribute("data-testid", "current-athlete-name");

		this.attempt = new H2();
		this.attempt.getElement().setAttribute("data-testid", "current-athlete-attempt");
		this.weight = new H2();
		this.weight.setText("");
		H1 time = new H1(createPassiveAthleteTimer());
		clearVerticalMargins(this.attempt);
		clearVerticalMargins(time);
		clearVerticalMargins(this.weight);

		this.buttons = announcerButtons(this.topBar);
		if (this.buttons != null) {
			this.buttons.setPadding(false);
			this.buttons.setMargin(false);
			this.buttons.setSpacing(true);
		}

		this.breaks = breakButtons(this.topBar);
		if (this.breaks != null) {
			this.breaks.setPadding(false);
			this.breaks.setMargin(false);
			this.breaks.setSpacing(true);
		}

		this.decisions = decisionButtons(this.topBar);
		if (this.decisions != null) {
			this.decisions.setPadding(false);
			this.decisions.setMargin(false);
			this.decisions.setSpacing(true);
			this.decisions.setAlignItems(FlexComponent.Alignment.BASELINE);
		}

		this.topBar.setSizeFull();
		this.topBar.add(topBarLeft, fullName, this.attempt, this.weight, time);
		if (this.buttons != null) {
			this.topBar.add(this.buttons);
		}
		if (this.breaks != null) {
			this.topBar.add(this.breaks);
		}
		if (this.decisions != null) {
			this.topBar.add(this.decisions);
		}

		this.topBar.setJustifyContentMode(FlexComponent.JustifyContentMode.AROUND);
		this.topBar.setAlignItems(FlexComponent.Alignment.CENTER);
		this.topBar.setAlignSelf(Alignment.CENTER, this.attempt, this.weight, time);
		this.topBar.setFlexGrow(0.5, fullName);
		this.topBar.setFlexGrow(0.0, topBarLeft);
		return this.topBar;
	}

	protected void createTopBarGroupSelect() {
		// there is already all the SQL filtering logic for the group attached
		// hidden field in the crudGrid part of the page so we just set that
		// filter.

		Group group = getFop().getGroup();
		logger.trace("initial setting group to {} {}", group, LoggerUtils.whereFrom());
		try {
			getGroupFilter().setValue(group);
		} catch (Exception e) {
			// no way to check for no items
		}

		this.topBarMenu = new MenuBar();
		MenuItem item;
		if (getFop().getGroup() != null) {
			item = this.topBarMenu.addItem(getFop().getGroup().getName());
			this.topBarMenu.addThemeVariants(MenuBarVariant.LUMO_SMALL);
			item.setEnabled(true);
		} else {
			// no group, no menu.
		}

		createTopBarSettingsMenu();

		// if this is made read-write, it needs to set values in
		// groupFilter and
		// call updateURLLocation
		// see AnnouncerContent for an example.
	}

	protected void createTopBarSettingsMenu() {
		this.topBarSettings = new MenuBar();
		this.topBarSettings.addThemeVariants(MenuBarVariant.LUMO_SMALL, MenuBarVariant.LUMO_TERTIARY_INLINE);
		MenuItem item2 = this.topBarSettings.addItem(new Icon(VaadinIcon.COG));
		SubMenu subMenu2 = item2.getSubMenu();
		MenuItem subItemSoundOn = subMenu2.addItem(
		        Translator.translate("Settings.TurnOnSound"),
		        e -> {
			        switchSoundMode(!this.isSilenced(), true);
			        e.getSource().setChecked(!this.isSilenced());
			        if (this.timer != null) {
				        this.timer.setSilenced(this.isSilenced());
			        }
			        updatePassiveTimerSoundMode();
		        });
		subItemSoundOn.setCheckable(true);
		subItemSoundOn.setChecked(!this.isSilenced());
	}

	protected HorizontalLayout decisionButtons(FlexLayout topBar2) {
		return null;
	}

	/**
	 * The filters at the top of the crudGrid
	 *
	 * @param crudGrid the crudGrid that will be filtered.
	 */
	protected void defineFilters(GridCrud<Athlete> crud) {

		this.lastNameFilter.setPlaceholder(Translator.translate("LastName"));
		this.lastNameFilter.setClearButtonVisible(true);
		this.lastNameFilter.setValueChangeMode(ValueChangeMode.EAGER);
		this.lastNameFilter.addValueChangeListener(e -> {
			crud.refreshGrid();
		});
		this.crudLayout.addFilterComponent(this.lastNameFilter);

		getGroupFilter().setPlaceholder(Translator.translate("Group"));
		List<Group> groups = GroupRepository.findAll();
		groups.sort(new NaturalOrderComparator<>());
		getGroupFilter().setItems(groups);
		getGroupFilter().setItemLabelGenerator(Group::getName);
		// hide because the top bar has it
		getGroupFilter().getStyle().set("display", "none");
		// note: group switching is done from the announcer menu, not in the grid
		// filters.
		this.crudLayout.addFilterComponent(getGroupFilter());

		if (this.attempts == null) {
			this.attempts = new HorizontalLayout();
			this.attempts.setHeight("100%");
		}
		this.attempts.getElement().setAttribute("style", "float: right");
		HorizontalLayout horizontalLayout = (HorizontalLayout) this.crudLayout.getFilterLayout();
		horizontalLayout.add(this.attempts);

		HorizontalLayout toolbarLayout = (HorizontalLayout) this.crudLayout.getToolbarLayout();
		toolbarLayout.setSizeUndefined();

		horizontalLayout.getParent().get().getElement().setAttribute("style", "width: 100%");
	}

	protected void displayLiveDecisions() {
		boolean noLights = !isLiveLights();
		if (!noLights) {
			setDecisionLights(null);
			getTopBarLeft().removeAll();
			createDecisionLights();
			getTopBarLeft().add(this.getDecisionLights());
		}
	}

	protected void do1Minute() {
		if (!hasAthleteTimerControl()) {
			return;
		}
		doForceTime(Competition.athleteTimerOneMinute);
	}

	protected void do2Minutes() {
		if (!hasAthleteTimerControl()) {
			return;
		}
		doForceTime(Competition.athleteTimerTwoMinutes);
	}

	private void doForceTime(int officialClock) {
		FOPEvent.ForceTime forceTime = new FOPEvent.ForceTime(officialClock, this.getOrigin());
		getFop().fopEventPost(forceTime);
		// the field of play adds the current athlete's extra minute
		Integer timeSet = forceTime.getTimeSet();
		updateResetButtons(getFop().getCurAthlete());
		passiveTimerDisplay(timeSet != null ? timeSet : officialClock);
	}

	/**
	 * Notifications for FOP events. Good/bad lifts are done in AnnouncerContent.
	 *
	 * Notification theme styling is done in META-INF/resources/frontend/styles/shared-styles.html
	 *
	 * @param text
	 * @param theme
	 */
	
	protected List<Notification> notifications = new ArrayList<>();
	protected Notification missingKgNotification;
	private ConfirmationDialog juryVotesPendingDialog;
	private boolean publicDisplay;
	protected void doNotification(String text, String theme) {
		doNotification(text, theme, "doNotification[" + theme + "]");
	}

	protected void doNotification(String text, String theme, String diagnosticTag) {
		doNotification(text, null, theme, diagnosticTag);
	}

	/**
	 * @param text  can contain HTML, comes from the translations
	 * @param notes plain text shown on its own line under the text, null if there is none
	 */
	protected void doNotification(String text, String notes, String theme, String diagnosticTag) {
		Notification n = new Notification();
		n.addThemeNames(theme.split(" "));
		n.setDuration(6000);
		Div label = new Div();
		Div message = new Div();
		message.getElement().setProperty("innerHTML", text);
		label.add(message);
		if (notes != null) {
			label.add(new Div(notes));
		}
		label.addClickListener((event) -> n.close());

		if (isCenterNotifications()) {
			label.getStyle().set("font-size", "x-large");
			n.setPosition(Position.MIDDLE);
		} else {
			label.getStyle().set("font-size", "large");
			n.setPosition(Position.TOP_START);
		}
		n.add(label);
		notifications.add(n);
		instrumentAndPace(n, diagnosticTag, null);
	}

	/**
	 * Pace notification openings by draining queued {@code open()} calls one at a time, separated by
	 * {@value #NOTIFICATION_PACING_MILLIS} ms. This is a mitigation for the observed symptom that a toast
	 * is, on rare occasions, not displayed; the exact cause is not confirmed. The visible behaviour is
	 * otherwise unchanged: toasts still appear in the same position and stack/scroll, just released a
	 * fraction of a second apart. Must be called on the UI thread.
	 */
	protected void paceNotificationOpen(Runnable openAction) {
		this.pendingNotificationOpens.add(openAction);
		scheduleNotificationTick();
	}

	private void scheduleNotificationTick() {
		if (this.notificationTickScheduled || this.pendingNotificationOpens.isEmpty()) {
			return;
		}
		UI ui = UI.getCurrent();
		if (ui == null) {
			ui = this.currentUI;
		}
		if (ui == null) {
			// no UI available to pace on; open immediately so nothing is lost
			Runnable next = this.pendingNotificationOpens.poll();
			if (next != null) {
				next.run();
			}
			return;
		}
		this.notificationTickScheduled = true;
		final UI tickUI = ui;
		new DelayTimer().schedule(() -> {
			try {
				tickUI.access(this::drainOneNotification);
			} catch (Exception e) {
				this.notificationTickScheduled = false;
			}
		}, NOTIFICATION_PACING_MILLIS);
	}

	private void drainOneNotification() {
		this.notificationTickScheduled = false;
		Runnable next = this.pendingNotificationOpens.poll();
		if (next != null) {
			next.run();
		}
		scheduleNotificationTick();
	}

	/**
	 * Instrument a notification and pace its opening. {@code openGuard} (may be {@code null}) is
	 * evaluated on the UI thread immediately before the (paced) open: if it returns {@code false} the
	 * open is skipped, which lets callers drop a notification that was closed or superseded while it was
	 * waiting in the pacing queue.
	 *
	 * The DOM {@code opened-changed} listener is the client-side confirmation that the browser put the
	 * notification in the DOM. Closed transitions are ignored to keep the diagnostics focused on the
	 * confirmation we care about. The timing baseline and the {@code server open()} log are taken at the
	 * real open, not at enqueue time, so the reported {@code +Nms} reflects the server-to-client
	 * round-trip rather than the pacing delay.
	 */
	protected void instrumentAndPace(Notification n, String tag, BooleanSupplier openGuard) {
		final String ctx = notifContext();
		final long[] openStamp = { 0L };
		n.getElement().addEventListener("opened-changed", e -> {
			boolean opened = e.getEventData().path("event.detail.value").asBoolean();
			if (!opened) {
				return;
			}
			long base = openStamp[0];
			if (FeatureSwitch.PLAYWRIGHT.isEffective()) {
				logger./*playwright*/warn("{}notif {} client opened +{}ms", ctx, tag,
				        base > 0 ? System.currentTimeMillis() - base : -1);
			}
		}).addEventData("event.detail.value");
		paceNotificationOpen(() -> {
			if (openGuard != null && !openGuard.getAsBoolean()) {
				return;
			}
			openStamp[0] = System.currentTimeMillis();
			logger.trace("{}notif {} server open()", ctx, tag);
			n.open();
		});
	}

	protected void traceAnnouncerHeaderClientRender() {
		traceAnnouncerClientRender(this.topBar, "header", TRACE_HEADER_CLIENT_RENDER_SCRIPT);
	}

	protected void traceAnnouncerGridClientRender(String tag) {
		if (this.getCrudGrid() == null) {
			return;
		}
		traceAnnouncerClientRender(this.getCrudGrid().getGrid(), tag, TRACE_GRID_CLIENT_RENDER_SCRIPT);
	}

	private void traceAnnouncerClientRender(Component component, String tag, String script) {
		if (!FeatureSwitch.PLAYWRIGHT.isEffective() || !(this instanceof AnnouncerContent)
		        || component == null || component.getUI().isEmpty()) {
			return;
		}
		final String ctx = notifContext();
		final long stamp = System.currentTimeMillis();
		try {
			component.getElement().executeJs(script).then(String.class, rendered -> {
				logger./*playwright*/warn("{}{} client rendered +{}ms {}", ctx, tag, System.currentTimeMillis() - stamp,
				        rendered != null ? rendered : "<null>");
			});
		} catch (RuntimeException e) {
			logger.debug("{}{} client render callback failed", ctx, tag, e);
		}
	}

	/**
	 * Context prefix for notification diagnostics, following the existing lifting log convention: a
	 * fixed-width FOP prefix plus a lowercase role token derived from the content class name, e.g.
	 * {@code FOP A    announcer } or {@code FOP B    marshall }.
	 */
	protected String notifContext() {
		String roleName = getClass().getSimpleName().replace("Content", "").toLowerCase();
		return FieldOfPlay.getLoggingName(getFop()) + roleName + " ";
	}

	protected void doStartTime() {
		if (!hasAthleteTimerControl()) {
			return;
		}
		long now = System.currentTimeMillis();
		long timeElapsed = now - this.previousStartMillis;
		IProxyTimer athleteTimer = getFop().getAthleteTimer();
		boolean running = athleteTimer.isRunning();
		if (timeElapsed > 100 && !running) {
			logger.debug("clock start {}ms running={}", timeElapsed, running);
			// the start may be refused; the clock and buttons follow the StartTime sent when the clock actually starts
			getFop().fopEventPost(new FOPEvent.TimeStarted(this.getOrigin()));
		} else {
			logger.debug("discarding duplicate clock start {}ms running={}", timeElapsed, running);
		}
		this.previousStartMillis = now;
	}

	protected void doStopTime() {
		if (!hasAthleteTimerControl()) {
			return;
		}
		long now = System.currentTimeMillis();
		long timeElapsed = now - this.previousStopMillis;
		boolean running = getFop().getAthleteTimer().isRunning();
		if (timeElapsed > 100 && running) {
			logger.debug("clock stop {}ms running={}", timeElapsed, running);
			getFop().fopEventPost(new FOPEvent.TimeStopped(this.getOrigin()));
			buttonsTimeStopped();
			passiveTimerPause(getFop().getAthleteTimer().getTimeRemainingAtLastStop());
		} else {
			logger.debug("discarding duplicate clock stop {}ms running={}", timeElapsed, running);
		}
		this.previousStopMillis = now;
	}

	protected void doToggleTime() {
		long now = System.currentTimeMillis();
		long timeElapsed = now - this.previousToggleMillis;
		if (timeElapsed > 100) {
			boolean running = getFop().getAthleteTimer().isRunning();
			if (running) {
				doStopTime();
			} else {
				doStartTime();
			}
		}
		this.previousToggleMillis = now;
	}

	protected PassiveTimerElement createPassiveAthleteTimer() {
		if (this.passiveTimer == null) {
			this.passiveTimer = new PassiveTimerElement();
			this.passiveTimer.setWarningThresholds(
			        Competition.athleteTimerInitialWarning / 1000.0D,
			        Competition.athleteTimerFinalWarning / 1000.0D);
			this.passiveTimer.setSoundUrls(
			        "local/sounds/" + Competition.athleteTimerInitialWarningSound + ".mp3",
			        "local/sounds/" + Competition.athleteTimerFinalWarningSound + ".mp3",
			        "local/sounds/" + Competition.athleteTimerTimeOverSound + ".mp3");
			// Sync with the FOP only once attached, so timer commands are sent with the
			// attach response and cannot be missed by the client (mirrors AthleteTimerElement).
			this.passiveTimer.addAttachListener(e -> syncPassiveTimerWithFop());
		}
		updatePassiveTimerSoundMode();
		return this.passiveTimer;
	}

	protected void updatePassiveTimerSoundMode() {
		if (this.passiveTimer == null) {
			return;
		}
		FieldOfPlay fop = getFop();
		this.passiveTimer.setSilent(isPassiveTimerSoundSilenced(fop != null && fop.isEmitSoundsOnServer()));
	}

	protected boolean isPassiveTimerSoundSilenced(boolean serverSound) {
		return this.isSilenced() || serverSound;
	}

	private void passiveTimerApplyState(boolean running, Integer milliseconds) {
		if (this.passiveTimer == null) {
			return;
		}
		updatePassiveTimerSoundMode();
		updatePassiveTimerInitialWarning();
		this.passiveTimer.applyState(running, milliseconds);
	}

	private void passiveTimerDisplay(Integer milliseconds) {
		if (this.passiveTimer != null) {
			updatePassiveTimerInitialWarning();
			this.passiveTimer.display(milliseconds);
		}
	}

	private void passiveTimerPause(Integer milliseconds) {
		if (this.passiveTimer != null) {
			updatePassiveTimerInitialWarning();
			this.passiveTimer.pause(milliseconds);
		}
	}

	private void passiveTimerStart(Integer milliseconds, long issuedAtMillis, boolean serverSound) {
		if (this.passiveTimer == null) {
			return;
		}
		this.passiveTimer.setSilent(isPassiveTimerSoundSilenced(serverSound));
		updatePassiveTimerInitialWarning();
		this.passiveTimer.start(milliseconds, issuedAtMillis);
	}

	private void updatePassiveTimerInitialWarning() {
		FieldOfPlay fop = getFop();
		int millis = fop != null ? fop.getAthleteInitialWarningMillis() : Competition.athleteTimerInitialWarning;
		this.passiveTimer.setInitialWarningThreshold(millis < 0 ? -1.0D : millis / 1000.0D);
	}

	private void syncPassiveTimerWithFop() {
		if (this.passiveTimer == null || getFop() == null) {
			return;
		}
		IProxyTimer athleteTimer = getFop().getAthleteTimer();
		if (athleteTimer == null) {
			return;
		}
		if (athleteTimer.isRunning()) {
			passiveTimerStart(athleteTimer.liveTimeRemaining(), System.currentTimeMillis(),
			        getFop().isEmitSoundsOnServer());
		} else {
			passiveTimerDisplay(athleteTimer.getTimeRemaining());
		}
	}

	private void passiveDecisionReset(FieldOfPlay fop) {
		if (this.decisionDisplay != null) {
			this.decisionDisplay.reset(fop != null && fop.isSingleReferee());
		}
	}

	protected void passiveDecisionShow(UIEvent.Decision event) {
		if (this.decisionDisplay != null) {
			this.decisionDisplay.showDecision(event.decision, event.ref1, event.ref2, event.ref3,
			        event.isSingleLight());
		}
	}

	protected void passiveLiveDecisionShow(UIEvent.RefereeUpdate event) {
		if (isLiveLights() && this.decisionDisplay != null) {
			this.decisionDisplay.showLiveDecisions(event.ref1, event.ref2, event.ref3, event.isSingleLight());
		}
	}

	protected void doUpdateTopBar(Athlete athlete, Integer timeAllowed) {
		if (this.title == null) {
			return;
		}
		this.displayedAthlete = athlete;

		UIEventProcessor.uiAccess(this.topBar, this.uiEventBus, () -> {
			Group group = getFop().getGroup();
			// ** this.setValue(group); // does nothing if already correct
			Integer attemptsDone = (athlete != null ? athlete.getAttemptsDone() : 0);
			updateResetButtons(athlete != null && attemptsDone < 6 ? athlete : null);
			// logger.debug("doUpdateTopBar {} {} {}", LoggerUtils.whereFrom(), athlete,
			// attemptsDone);
			if (athlete != null && attemptsDone < 6) {
				if (!this.initialBar) {
					String lastName2 = athlete.getDisplayLastName();
					this.lastName.setText(lastName2 != null ? lastName2.toUpperCase() : "");
					String firstName2 = athlete.getDisplayFirstName();
					this.firstName.setText(firstName2 != null ? firstName2 : "");
					Integer startNumber2 = athlete.getStartNumber();
					String startNumberText = (startNumber2 != null && startNumber2 > 0 ? startNumber2.toString()
					        : null);
					if (startNumberText != null) {
						this.startNumber.setText(startNumberText);
						if (startNumberText.isBlank()) {
							this.startNumber.setVisible(false);
						} else {
							this.startNumber.setVisible(true);
							this.startNumber.getStyle().set("font-size", "normal");
						}
					} else {
						this.startNumber.setText("\u26A0");
						this.startNumber.setTitle(Translator.translate("StartNumbersNotSet"));
						this.startNumber.setVisible(true);
						this.startNumber.getStyle().set("font-size", "smaller");
					}
					getAthleteTimerComponent().getElement().getStyle().set("visibility", "visible");
					updateExtraTimeIndicator(athlete);
					this.attempt.setText(formatAttemptNumber(athlete));
					Integer nextAttemptRequestedWeight = athlete.getNextAttemptRequestedWeight();
					this.weight.setText(
					        (nextAttemptRequestedWeight != null ? nextAttemptRequestedWeight.toString() : "\u2013")
					                + Translator.translate("KgSymbol"));
					IProxyTimer athleteTimer = getFop().getAthleteTimer();
					if (athleteTimer != null && athleteTimer.isRunning()) {
						buttonsTimeStarted();
					} else {
						buttonsTimeStopped();
					}
				}
			} else {
				topBarWarning(group, attemptsDone, getFop().getState(), getFop().getLiftingOrder());
			}
			if (getFop().getState() != FOPState.BREAK && this.breakDialog != null && this.breakDialog.isOpened()) {
				this.breakDialog.close();
			}
			traceAnnouncerHeaderClientRender();
		});
	}

	/** The timekeeper and the announcer must know that the clocks of this athlete include an extra minute. */
	private void updateExtraTimeIndicator(Athlete athlete) {
		H3 wrapper = getFirstNameWrapper();
		if (wrapper == null) {
			return;
		}
		// the top bar may have been rebuilt since the indicator was created
		if (this.extraTimeIndicator == null
		        || !this.extraTimeIndicator.getParent().map(p -> p == wrapper).orElse(false)) {
			this.extraTimeIndicator = new Span(Translator.translate("Athlete.ExtraTimeShort"));
			this.extraTimeIndicator.getElement().getThemeList().addAll(List.of("badge", "contrast"));
			this.extraTimeIndicator.getStyle().set("margin-left", "1em").set("font-size", "75%");
			this.extraTimeIndicator.getElement().setAttribute("data-testid", "current-athlete-extra-time");
			wrapper.add(this.extraTimeIndicator);
		}
		this.extraTimeIndicator.setVisible(athlete != null && athlete.isExtraTime());
	}

	protected void fillTopBarLeft() {
		this.title = new H4();
		this.title.setText(getTopBarTitle());
		this.title.setClassName("topBarTitle");
		this.title.getStyle().set("margin-top", "0px").set("margin-bottom", "0px").set("font-weight", "normal");
		getTopBarLeft().add(this.title);
		if (this.topBarMenu != null) {
			getTopBarLeft().add(this.topBarMenu);
		}
		if (this.topBarSettings != null) {
			getTopBarLeft().add(this.topBarSettings);
		}
		getTopBarLeft().setAlignItems(Alignment.CENTER);
		getTopBarLeft().setPadding(true);
		getTopBarLeft().setId("topBarLeft");
	}

	protected OwlcmsCrudGrid<Athlete> getCrudGrid() {
		return this.crudGrid;
	}

	protected HorizontalLayout getDecisionLights() {
		return this.decisionLights;
	}

	protected ComboBox<Gender> getGenderFilter() {
		return this.genderFilter;
	}

	protected Object getOrigin() {
		return this;
	}

	protected HorizontalLayout getTopBarLeft() {
		return this.topBarLeft;
	}

	protected String getTopBarTitle() {
		return this.topBarTitle;
	}

	protected void hideLiveDecisions() {
		getTopBarLeft().removeAll();
		fillTopBarLeft();
	}

	/**
	 *
	 */
	protected void init() {
		this.id = IdUtils.getTimeBasedId();
		OwlcmsCrudFormFactory<Athlete> crudFormFactory = createFormFactory();
		this.athleteEditingFormFactory = crudFormFactory;
		this.setCrudGrid(createCrudGrid(crudFormFactory));
		this.crudLayout = (OwlcmsGridLayout) this.getCrudGrid().getCrudLayout();
		defineFilters(this.getCrudGrid());
		this.getGroupFilter().setValue(getGroup());
		fillHW(this.getCrudGrid(), this);
		setDownSilenced(true);
	}

	protected HorizontalLayout layoutBreakButtons() {
		this.breakButton.getElement().setAttribute("theme", "secondary error");
		this.breakButton.getElement().setAttribute("title", Translator.translate("BreakButton.Caption"));

		HorizontalLayout buttons = new HorizontalLayout(this.breakButton);
		buttons.setAlignItems(FlexComponent.Alignment.BASELINE);
		return buttons;
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see com.vaadin.flow.component.Component#onAttach(com.vaadin.flow.component. AttachEvent)
	 */
	@Override
	protected void onAttach(AttachEvent attachEvent) {
		currentUI = attachEvent.getUI();;
		// Keep pending opens: ordinary warnings, including marshal weight-change notifications, use this queue.
		this.notificationTickScheduled = false;
		// create the top bar.
		syncWithFop(true, getFop());
		// we listen on uiEventBus.
		this.uiEventBus = uiEventBusRegister(this, getFop());
	}

	// protected void syncWithFOP(boolean refreshGrid) {
	// OwlcmsSession.withFop((fop) -> {
	// syncWithFop(refreshGrid, fop);
	// });
	// }

	protected void setCrudGrid(OwlcmsCrudGrid<Athlete> crudGrid) {
		this.crudGrid = crudGrid;
	}

	protected void setDecisionLights(HorizontalLayout decisionLights) {
		this.decisionLights = decisionLights;
	}

	protected void setGenderFilter(ComboBox<Gender> genderFilter) {
		this.genderFilter = genderFilter;
	}

	protected void setGroupFilter(ComboBox<Group> groupFilter) {
		this.groupFilter = groupFilter;
	}

	protected void setTopBarLeft(HorizontalLayout topBarLeft) {
		this.topBarLeft = topBarLeft;
	}

	/**
	 * @param topBarTitle the topBarTitle to set
	 */
	protected void setTopBarTitle(String title) {
		this.topBarTitle = title;
	}

	protected void syncWithFop(boolean refreshGrid, FieldOfPlay fop) {
		createTopBarGroupSelect();

		if (refreshGrid) {
			// ** this.setValue(fopGroup);
			if (this.getCrudGrid() != null) {
				if (this instanceof MarshallContent && isStartOrder()) {
					// sort by start number by default.
					// underlying source is lift order, so clearing the sort arrow gives back lift order.
					List<GridSortOrder<Athlete>> sortOrder = new ArrayList<>();
					Grid<Athlete> grid = this.crudGrid.getGrid();
					Column<Athlete> col = grid.getColumnByKey("startNumber");
					sortOrder.add(new GridSortOrder<>(col, SortDirection.ASCENDING));
					grid.sort(sortOrder);
				} else {
					// underlying order (lift order)
					this.getCrudGrid().sort(null);
				}
				this.getCrudGrid().refreshGrid();
				traceAnnouncerGridClientRender("grid syncWithFop");
			}
		}

		Athlete curAthlete2 = fop.getCurAthlete();
		FOPState state = fop.getState();
		boolean groupDone = state == FOPState.BREAK && fop.getBreakType() == BreakType.GROUP_DONE;
		if (state == FOPState.INACTIVE || groupDone || (state == FOPState.BREAK && fop.getGroup() == null)) {
			getRouterLayout().setMenuTitle(getMenuTitle());
			getRouterLayout().setMenuArea(createInitialBar());
			getRouterLayout().updateHeader(false);

			this.warning.setText(Translator.translate("IdlePlatform"));
			if (groupDone || curAthlete2 == null || curAthlete2.getAttemptsDone() >= 6 || fop.getLiftingOrder().size() == 0) {
				topBarWarning(fop.getGroup(), groupDone ? 6 : curAthlete2 == null ? 0 : curAthlete2.getAttemptsDone(),
				        fop.getState(), fop.getLiftingOrder());
			}
			if (state == FOPState.BREAK) {
				busyBreakButton();
			} else {
				quietBreakButton(Translator.translate("Pause"));
			}
		} else {
			getRouterLayout().setMenuTitle("");
			getRouterLayout().setMenuArea(createTopBar());
			getRouterLayout().updateHeader(false);
			if (state == FOPState.BREAK) {
				// logger.debug("break");
				if (this.buttons != null) {
					this.buttons.setVisible(false);
				}
				if (this.decisions != null) {
					this.decisions.setVisible(false);
				}
				busyBreakButton();
			} else {
				// logger.debug("notBreak");
				if (this.buttons != null) {
					this.buttons.setVisible(hasAthleteTimerControl());
				}
				if (this.decisions != null) {
					this.decisions.setVisible(hasDecisionButtonsControl());
				}
				if (this.breakButton == null) {
					logger.debug("breakButton is null\n{}", LoggerUtils.stackTrace());
				}
				if (this.breakButton != null) {
					quietBreakButton(
					        this instanceof MarshallContent ? Translator.translate("StopCompetition")
					                : Translator.translateOrElseEmpty("Pause"));
				}
			}
			if (this.breakButton != null) {
				this.breakButton.setEnabled(hasBreakTimerControl());
			}
			Athlete curAthlete = fop.getCurAthlete();
			int timeRemaining = fop.getAthleteTimer().liveTimeRemaining();
			doUpdateTopBar(curAthlete, timeRemaining);
		}
	}

	protected void topBarWarning(Group group, Integer attemptsDone, FOPState state, List<Athlete> liftingOrder) {
		if (group == null) {
			String string = Translator.translate("NoGroupSelected");
			String text = group == null ? "\u2013" : string;
			if (!this.initialBar) {
				logger.debug("initial bar");
				topBarMessage(string, text);
			} else {
				logger.debug("hiding buttons");
				hideButtons();
				this.warning.setText(string);
			}
		} else if (attemptsDone >= 6) {
			String string = Translator.translate("Group_number_done", group.getName());
			String text = group == null ? "\u2013" : string;
			if (!this.initialBar) {
				topBarMessage(string, text);
			} else {
				if (this.introCountdownButton != null) {
					this.introCountdownButton.setVisible(false);
				}
				if (this.startLiftingButton != null) {
					this.startLiftingButton.setVisible(false);
				}
				if (this.showResultsButton != null) {
					this.showResultsButton.setVisible(true);
				}
				if (this.startNumber != null) {
					this.startNumber.setVisible(false);
				}
				this.warning.setText(string);
			}
		} else if (liftingOrder.size() == 0) {
			String string = Translator.translate("No_weighed_in_athletes");
			String text = group == null ? "\u2013" : string;
			if (!this.initialBar) {
				topBarMessage(string, text);
			} else {
				hideButtons();
				this.warning.setText(string);
			}
		}
	}

	/**
	 * Update URL location on explicit group selection
	 *
	 * @param ui       the ui
	 * @param location the location
	 * @param newGroup the new group
	 */
	protected void updateURLLocation(UI ui, Location location, Group newGroup) {
		// change the URL to reflect fop group
		HashMap<String, List<String>> params = new HashMap<>(location.getQueryParameters().getParameters());
		
		// CRITICAL: Preserve the FOP from this content's context
		// The session FOP may have changed due to cross-FOP events, but we must maintain
		// the FOP that corresponds to this page's actual context
		FieldOfPlay pageFop = this.getFop();
		if (pageFop != null) {
			params.put("fop", Arrays.asList(pageFop.getName()));
		}

		if (newGroup != null && !isIgnoreGroupFromURL()) {
			params.put("group", Arrays.asList(newGroup.getName()));
		} else {
			params.remove("group");
		}
		Location newLocation = new Location(location.getPath(), new QueryParameters(URLUtils.cleanParams(params)));
		URLUtils.replaceState(ui.getPage().getHistory(), null, newLocation, location);
	}

	/**
	 * @return the athleteEditingFormFactory
	 */
	private OwlcmsCrudFormFactory<Athlete> getAthleteEditingFormFactory() {
		return this.athleteEditingFormFactory;
	}

	private TimerElement getBreakTimerElement() {
		return this.breakTimerElement;
	}

	private void hideButtons() {
		if (this.introCountdownButton != null) {
			this.introCountdownButton.setVisible(false);
		}
		if (this.startLiftingButton != null) {
			this.startLiftingButton.setVisible(false);
		}
		if (this.showResultsButton != null) {
			this.showResultsButton.setVisible(false);
		}
		if (this.startNumber != null) {
			this.startNumber.setVisible(false);
		}
	}

	private void topBarMessage(String string, String text) {
		this.lastName.setText(text);
		this.firstName.setText("");
		Component athleteTimerComponent = getAthleteTimerComponent();
		if (athleteTimerComponent != null) {
			athleteTimerComponent.getElement().getStyle().set("visibility", "hidden");
		}
		this.attempt.setText("");
		this.weight.setText("");
		if (this.warning != null) {
			this.warning.setText(string);
		}
	}

	private Component getAthleteTimerComponent() {
		return this.passiveTimer != null ? this.passiveTimer : this.timer;
	}

	/**
	 * display a warning to other Technical Officials that marshall has changed weight for current athlete
	 *
	 * @param e
	 * @param athlete
	 * @param fop
	 */
	private void warnOthersIfCurrent(UIEvent e, Athlete athlete, FieldOfPlay fop) {
		// the lifting order is actually ready after a decision
		if (!(e instanceof UIEvent.LiftingOrderUpdated || e instanceof UIEvent.Decision)) {
			return;
		}

		// the athlete currently displayed is not necessarily the fop curAthlete,
		// because the lifting order has been recalculated behind the scenes
		Athlete curDisplayAthlete = this.displayedAthlete;

		// marshal weight change warnings not to self and not to announcer
		boolean showDeclarationsToAnnouncer = isDeclarations();
		boolean showDeclarations = (showDeclarationsToAnnouncer || !(this instanceof AnnouncerContent));
		if (this != e.getOrigin() && curDisplayAthlete != null
		        && e instanceof UIEvent.LiftingOrderUpdated
		        && showDeclarations
		        && curDisplayAthlete.equals(((UIEvent.LiftingOrderUpdated) e).getChangingAthlete())) {
			String text = null;
			String diagnosticTag = null;
			int declaring = curDisplayAthlete.isDeclaring();
			if (declaring > 0) {
				text = Translator.translate("Declaration_current_athlete_with_change", curDisplayAthlete.getDisplayFullName());
				diagnosticTag = "declaration[currentWithChange]";
			} else if (declaring == 0) {
				text = Translator.translate("Declaration_current_athlete", curDisplayAthlete.getDisplayFullName());
				diagnosticTag = "declaration[current]";
			} else {
				text = Translator.translate("Weight_change_current_athlete", curDisplayAthlete.getDisplayFullName());
				diagnosticTag = "marshalWeightChange[currentAthlete]";
			}
			if (text != null && !ackDialogIsOpened()) {
				doNotification(text, "warning", diagnosticTag);
			}
		}

		List<Athlete> liftingOrder = fop.getLiftingOrder();
		Athlete curAthlete = liftingOrder != null && !liftingOrder.isEmpty() ? liftingOrder.get(0) : null;
		// logger.debug("warnOthersIfCurrent {}",curAthlete);
		if (curAthlete != null) {
			Integer newWeight = curAthlete.getNextAttemptRequestedWeight();

			// avoid duplicate info to officials
			if (e instanceof UIEvent.LiftingOrderUpdated
			        && !(this instanceof MarshallContent) && !(this instanceof TimekeeperContent)
			        && newWeight != null && newWeight > 0
			        && Integer.compare(this.prevWeight, newWeight) != 0) {
				// logger.debug("warnOthersIfCurrent {} {} {} -- {}", curAthlete, this.prevWeight, newWeight, LoggerUtils.whereFrom());
				if (!ackDialogIsOpened()) {
					doNotification(Translator.translate("Notification.WeightToBeLoaded", newWeight), "info",
					        "weightToBeLoaded");
				}
				this.prevWeight = newWeight;
			}

			if (e instanceof UIEvent.LiftingOrderUpdated && curDisplayAthlete != null && !curDisplayAthlete.equals(curAthlete)) {
				String text = Translator.translate("ChangeOfAthlete", curAthlete.getDisplayFullName());
				if (text != null && !ackDialogIsOpened()) {
					doNotification(text, changeOfAthleteNotes(curAthlete), "warning", "changeOfAthlete");
				}
			}
				
		}

	}

	/** @return what to show under the name of the athlete being called, null if nothing. Overridden for the speaker. */
	protected String changeOfAthleteNotes(Athlete athlete) {
		return null;
	}

	public boolean ackDialogIsOpened() {
		return this.stoppageAckNotification != null && this.stoppageAckNotification.isOpened();
	}
	
	@Override
	public void setPublicDisplay(boolean publicDisplay) {
		this.publicDisplay = publicDisplay;
	}

	@Override
	public boolean isPublicDisplay() {
		return publicDisplay;
	}

}
