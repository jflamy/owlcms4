/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/

package app.owlcms.nui.lifting;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

import org.apache.commons.lang3.BooleanUtils;
import org.slf4j.LoggerFactory;
import org.vaadin.crudui.crud.CrudOperation;

import com.github.appreciated.css.grid.GridLayoutComponent.ColumnAlign;
import com.github.appreciated.css.grid.GridLayoutComponent.RowAlign;
import com.github.appreciated.css.grid.sizes.Flex;
import com.github.appreciated.css.grid.sizes.Int;
import com.github.appreciated.css.grid.sizes.Length;
import com.github.appreciated.css.grid.sizes.Repeat;
import com.github.appreciated.layout.GridLayout;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.ShortcutRegistration;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment;
import com.vaadin.flow.component.orderedlayout.FlexComponent.JustifyContentMode;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.BinderValidationStatus;
import com.vaadin.flow.data.binder.BindingValidationStatus;
import com.vaadin.flow.data.binder.ValidationResult;
import com.vaadin.flow.data.converter.StringToDoubleConverter;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.dom.ClassList;

import app.owlcms.access.Principal;
import app.owlcms.apputils.NotificationUtils;
import app.owlcms.audit.AuditActor;
import app.owlcms.audit.FopAudit;
import app.owlcms.components.fields.ValidationUtils;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteCardValues;
import app.owlcms.data.athlete.AthleteEditAccess;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.ConcurrentEditCheck;
import app.owlcms.data.athlete.RegistrationEditCheck;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.RecordsRebuild;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.nui.crudui.OwlcmsCrudFormFactory;
import app.owlcms.nui.shared.ConcurrentEditDialog;
import app.owlcms.nui.shared.CustomFormFactory;
import app.owlcms.nui.shared.IAthleteEditing;
import app.owlcms.nui.shared.FormSaveTask;
import app.owlcms.spreadsheet.PAthlete;
import app.owlcms.uievents.UIEvent;
import app.owlcms.uievents.UIEvent.Notification;
import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import app.owlcms.utils.HtmlSanitizer;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.nui.shared.SafeEventBusRegistration;
import ch.qos.logback.classic.Logger;

@SuppressWarnings("serial")
public class AthleteCardFormFactory extends OwlcmsCrudFormFactory<Athlete> implements CustomFormFactory<Athlete> {

	private static final String CHECKBOX_MARGIN = "0em";
	final private static Logger logger = (Logger) LoggerFactory.getLogger(AthleteCardFormFactory.class);
	private static final int HEADER = 1;
	private static final int AUTOMATIC = HEADER + 1;
	private static final int DECLARATION = AUTOMATIC + 1;
	private static final int CHANGE1 = DECLARATION + 1;
	private static final int CHANGE2 = CHANGE1 + 1;
	private static final int ACTUAL = CHANGE2 + 1;
	private static final int CUSTOM = ACTUAL + 1;
	private static final int LEFT = 1;
	private static final int SNATCH1 = LEFT + 1;
	private static final int SNATCH2 = SNATCH1 + 1;
	private static final int SNATCH3 = SNATCH2 + 1;
	private static final int CJ1 = SNATCH3 + 1;
	private static final int CJ2 = CJ1 + 1;
	private static final int CJ3 = CJ2 + 1;
	/**
	 * text field array to facilitate setting focus when form is opened
	 */
	private TextField[][] textfields = new TextField[CUSTOM][CJ3];
	private TextField cj1ActualLift;
	private TextField cj1Change1;
	private TextField cj1Change2;
	private TextField cj1Declaration;
	private TextField cj2ActualLift;
	private TextField cj2AutomaticProgression;
	private TextField cj2Change1;
	private TextField cj2Change2;
	private TextField cj2Declaration;
	private TextField cj3ActualLift;
	private TextField cj3AutomaticProgression;
	private TextField cj3Change1;
	private TextField cj3Change2;
	private TextField cj3Declaration;
	private Paragraph startingTotalInfoLabel;
	private Paragraph startingTotalDebtLabel;
	private Athlete editedAthlete;
	private GridLayout gridLayout;
	private Checkbox ignoreErrorsCheckbox;
	private Boolean liftResultChanged;
	private Button operationButton;
	private Component operationButtonIcon;
	private String operationButtonTheme;
	private ShortcutRegistration operationShortcut;
	private boolean operationShortcutAllowed;
	private boolean operationShortcutEnabled;
	private boolean acceptingStartingWeightViolation;
	private boolean startingWeightConfirmationRequired;
	private Button acceptChangeButton;
	private Button cancelButton;
	private IAthleteEditing origin;
	private Athlete originalAthlete;
	private boolean cardExtraTime;
	private ConcurrentEditCheck concurrentEditCheck;
	private FormSaveTask saveTask;
	private TextField snatch1ActualLift;
	private TextField snatch1Change1;
	private TextField snatch1Change2;
	private TextField snatch1Declaration;
	private TextField snatch2ActualLift;
	private TextField snatch2AutomaticProgression;
	private TextField snatch2Change1;
	private TextField snatch2Change2;
	private TextField snatch2Declaration;
	private TextField snatch3ActualLift;
	private TextField snatch3AutomaticProgression;
	private TextField snatch3Change1;
	private TextField snatch3Change2;
	private TextField snatch3Declaration;
	private BinderValidationStatus<Athlete> status;
	private Boolean updatingResults;
	private final Principal editor;
	private final Object auditOrigin;
	private boolean editable;
	private boolean sharedEditor;
	private boolean allowSessionInProgress;
	private Runnable cardSaved;
	private Runnable cardDiscarded;
	private Runnable cardClosedByLifting;
	private boolean cardTabSelected = true;

	public void setCardTabSelected(boolean selected) {
		this.cardTabSelected = selected;
	}

	/**
	 * @param closedByLifting runs on the UI thread when the athlete gets the down signal or a decision on the platform
	 *                        where the athlete's session is selected; the Card tab cannot close alone, so this closes
	 *                        its whole form without confirmation
	 */
	public AthleteCardFormFactory setSharedEditor(FormSaveTask task, Runnable saved, Runnable discarded,
	        Runnable closedByLifting, boolean allowSessionInProgress) {
		this.sharedEditor = true;
		this.allowSessionInProgress = allowSessionInProgress;
		this.saveTask = task;
		this.cardSaved = saved;
		this.cardDiscarded = discarded;
		this.cardClosedByLifting = closedByLifting;
		return this;
	}

	/**
	 * Card body. While it is attached, it listens on the FOP UI bus so that the card closes when its athlete gets the
	 * down signal or a decision. A standalone card listens on its page's platform; a Card tab listens on the platform
	 * where the athlete's session is selected, if any. It unsubscribes when detached, because the factory builds a new
	 * instance for every card.
	 */
	private class FormComponent extends VerticalLayout {
		private static final long serialVersionUID = 1L;
		private final Athlete cardAthlete;
		private EventBus fopUiEventBus;

		FormComponent(Athlete cardAthlete) {
			this.cardAthlete = cardAthlete;
			addAttachListener(e -> subscribe());
			addDetachListener(e -> unsubscribe());
		}

		@Subscribe
		public void onDownSignal(UIEvent.DownSignal e) {
			FieldOfPlay fop = e.getFop();
			closeIfCardAthlete(e, fop == null ? null : fop.getCurAthlete());
		}

		/**
		 * The lifting order moves to the next athlete right after the decision, so the current athlete may already be
		 * someone else. The event carries the athlete the decision is about.
		 */
		@Subscribe
		public void onDecision(UIEvent.Decision e) {
			closeIfCardAthlete(e, e.getAthlete());
		}

		private void subscribe() {
			FieldOfPlay fop = AthleteCardFormFactory.this.sharedEditor
			        ? (this.cardAthlete != null ? OwlcmsFactory.getFOPWithGroup(this.cardAthlete.getGroup()) : null)
			        : AthleteCardFormFactory.this.origin.getFop();
			if (fop == null) {
				return;
			}
			unsubscribe();
			this.fopUiEventBus = fop.getUiEventBus();
			SafeEventBusRegistration.registerSubscriber(this, this.fopUiEventBus);
		}

		private void unsubscribe() {
			if (this.fopUiEventBus != null) {
				SafeEventBusRegistration.unregisterSubscriber(this, this.fopUiEventBus);
				this.fopUiEventBus = null;
			}
		}

		private void closeIfCardAthlete(UIEvent e, Athlete liftingAthlete) {
			UIEventProcessor.uiAccess(this, this.fopUiEventBus, e, () -> {
				FieldOfPlay fop = e.getFop();
				if (!isAttached() || fop == null || this.cardAthlete == null
				        || !this.cardAthlete.equals(liftingAthlete)) {
					return;
				}
				logger.info("{}Athlete card closed on event {} for athlete {}", FieldOfPlay.getLoggingName(fop),
				        e.getClass().getSimpleName(), this.cardAthlete.getId());
				if (AthleteCardFormFactory.this.sharedEditor) {
					AthleteCardFormFactory.this.cardClosedByLifting.run();
				} else {
					AthleteCardFormFactory.this.origin.closeDialog();
				}
				NotificationUtils.centeredError(
				        Translator.translate("Athlete.ClosedByDecision", this.cardAthlete.getDisplayFullName()), 3000);
			});
		}
	}

	public AthleteCardFormFactory(Principal editor, Object auditOrigin, Class<Athlete> domainType, IAthleteEditing origin) {
		super(domainType);
		this.editor = editor;
		this.auditOrigin = auditOrigin;
		this.origin = origin;
	}

	/**
	 * @see app.owlcms.nui.shared.CustomFormFactory#add(app.owlcms.data.athlete.Athlete)
	 */
	@Override
	public Athlete add(Athlete athlete) {
		AthleteRepository.save(athlete);
		return athlete;
	}

	/**
	 * Add bean-level validations
	 *
	 * @see org.vaadin.crudui.form.AbstractAutoGeneratedCrudFormFactory#buildBinder(org.vaadin.crudui.crud.CrudOperation, java.lang.Object)
	 */
	@Override
	public Binder<Athlete> buildBinder(CrudOperation operation, Athlete doNotUse) {
		// we do *not* use the athlete provided by the grid selection. For some reason,
		// the grid selector returns a copy on the first invocation, instead of the
		// underlying object.
		// we use editedAthlete, which this form retrieves from the underlying data
		// source
		Athlete editedAthlete2 = getEditedAthlete();
		this.binder = super.buildBinder(operation, editedAthlete2);
		logger.trace("athlete from grid={} edited={}", doNotUse, editedAthlete2);
		return this.binder;

	}

	/**
	 * @see app.owlcms.nui.shared.CustomFormFactory#buildCaption(org.vaadin.crudui.crud.CrudOperation, app.owlcms.data.athlete.Athlete)
	 */
	@Override
	public String buildCaption(CrudOperation operation, final Athlete aFromDb) {
		// If getDisplayFullId() is null, caller will build a default caption, so this is safe
		Integer startNumber = aFromDb.getStartNumber();
		Integer entryTotal = aFromDb.getEntryTotal();
		String entryString = "";
		if (entryTotal != null && entryTotal > 0 && FeatureSwitch.ATHLETE_CARD_ENTRY_TOTAL.isEffective()) {
			entryString = " (" + Translator.translate("Results.Entry_abbrev") + " = " + entryTotal + ")";
		}
		return (startNumber != null ? "[" + startNumber + "] " : "") + aFromDb.getDisplayFullId() + entryString;
	}

	@Override
	public Component buildCaptionBadge(CrudOperation operation, Athlete domainObject) {
		if (!this.cardExtraTime) {
			return null;
		}
		Span badge = new Span(Translator.translate("Athlete.ExtraTimeShort"));
		badge.getElement().getThemeList().add("badge");
		badge.getStyle()
		        .set("background-color", "#FFC107")
		        .set("color", "#000000")
		        .set("font-weight", "600")
		        .set("margin-left", "0.6em")
		        .set("vertical-align", "middle");
		badge.getElement().setAttribute("data-testid", "athlete-card-extra-time");
		return badge;
	}

	/**
	 * @see app.owlcms.nui.crudui.OwlcmsCrudFormFactory#buildFooter(org.vaadin.crudui.crud.CrudOperation, java.lang.Object,
	 *      com.vaadin.flow.component.ComponentEventListener, com.vaadin.flow.component.ComponentEventListener,
	 *      com.vaadin.flow.component.ComponentEventListener)
	 */
	@Override
	public Component buildFooter(CrudOperation operation, Athlete unused,
	        ComponentEventListener<ClickEvent<Button>> cancelButtonClickListener,
	        ComponentEventListener<ClickEvent<Button>> unused2, ComponentEventListener<ClickEvent<Button>> unused3,
	        boolean shortcutEnter,
	        Button... buttons) {
		if (!this.editable) {
			return new HorizontalLayout(buildCancelButton(cancelButtonClickListener));
		}
		ComponentEventListener<ClickEvent<Button>> postOperationCallBack = (e) -> {
		};
		setOperationShortcutEnabled(false);
		if (this.operationShortcut != null) {
			this.operationShortcut.remove();
			this.operationShortcut = null;
		}
		this.operationShortcutAllowed = operation == CrudOperation.UPDATE && shortcutEnter;
		this.operationButton = null;
		this.acceptChangeButton = null;
		if (operation == CrudOperation.UPDATE) {
			this.operationButton = buildOperationButton(CrudOperation.UPDATE, getEditedAthlete(),
			        postOperationCallBack);
			this.acceptChangeButton = buildAcceptChangeButton(CrudOperation.UPDATE, getEditedAthlete(),
			        postOperationCallBack);
		} else if (operation == CrudOperation.ADD) {
			this.operationButton = buildOperationButton(CrudOperation.ADD, getEditedAthlete(), postOperationCallBack);
		}
		Button deleteButton = buildDeleteButton(CrudOperation.DELETE, getEditedAthlete(), null);
		Component withdrawButtons = buildWithdrawButtons();
		Checkbox forcedCurrentCheckbox = buildForcedCurrentCheckbox();
		Checkbox allowResultsEditing = buildAllowResultsEditingCheckbox();
		this.cancelButton = buildCancelButton(cancelButtonClickListener);

		HorizontalLayout footerLayout = new HorizontalLayout();
		footerLayout.setWidth("100%");
		footerLayout.setSpacing(true);
		footerLayout.setPadding(false);
		footerLayout.setAlignItems(Alignment.START);

		// Add checkboxes first (left side)
		VerticalLayout vl = new VerticalLayout();
		if (forcedCurrentCheckbox != null && operation != CrudOperation.ADD) {
			vl.setSizeUndefined();
			vl.setPadding(false);
			vl.setMargin(false);
			vl.setSpacing(true);
			vl.add(allowResultsEditing);
			vl.add(forcedCurrentCheckbox);
			footerLayout.add(vl);
			footerLayout.setVerticalComponentAlignment(Alignment.START, vl);
		}

		if (deleteButton != null && operation != CrudOperation.ADD) {
			footerLayout.add(deleteButton);
			footerLayout.setVerticalComponentAlignment(Alignment.START, deleteButton);
		}
		if (withdrawButtons != null && operation != CrudOperation.ADD) {
			footerLayout.add(withdrawButtons);
			footerLayout.setVerticalComponentAlignment(Alignment.START, withdrawButtons);
		}

		NativeLabel spacer = new NativeLabel();

		footerLayout.add(spacer);// , operationTrigger);

		// Create vertical layout for operation buttons with matching widths
		VerticalLayout buttonStack = new VerticalLayout();
		buttonStack.setPadding(false);
		buttonStack.setMargin(false);
		buttonStack.setSpacing(true);
		buttonStack.setSizeUndefined();

		if (this.operationButton != null) {
			this.operationButtonIcon = this.operationButton.getIcon();
			this.operationButtonTheme = this.operationButton.getElement().getAttribute("theme");
			this.operationButton.setWidth("240px");
			buttonStack.add(this.operationButton);
			setOperationShortcutEnabled(true);
		}
		if (this.acceptChangeButton != null) {
			this.acceptChangeButton.setWidth("240px");
			this.acceptChangeButton.setVisible(false);
			buttonStack.add(this.acceptChangeButton);
		}
		if (this.cancelButton != null) {
			this.cancelButton.setWidth("240px");
			buttonStack.add(this.cancelButton);
		}

		footerLayout.add(buttonStack);
		footerLayout.setVerticalComponentAlignment(Alignment.START, buttonStack);
		footerLayout.setFlexGrow(1.0, vl);
		if (this.operationShortcutAllowed && this.operationButton != null) {
			this.operationShortcut = Shortcuts.addShortcutListener(footerLayout, () -> {
				boolean valid = this.binder.validate().isOk();
				if (valid && this.operationShortcutEnabled && this.cardTabSelected) {
					this.operationButton.click();
				}
			}, Key.ENTER);
			this.operationShortcut.allowBrowserDefault();
		}
		return footerLayout;
	}

	/**
	 * @see app.owlcms.nui.shared.CustomFormFactory#buildNewForm(org.vaadin.crudui.crud.CrudOperation, app.owlcms.data.athlete.Athlete, boolean,
	 *      com.vaadin.flow.component.ComponentEventListener, com.vaadin.flow.component.ComponentEventListener,
	 *      com.vaadin.flow.component.ComponentEventListener, com.vaadin.flow.component.button.Button)
	 */
	@Override
	public Component buildNewForm(CrudOperation operation, Athlete aFromList, boolean readOnly,
	        ComponentEventListener<ClickEvent<Button>> cancelButtonClickListener,
	        ComponentEventListener<ClickEvent<Button>> updateButtonClickListener,
	        ComponentEventListener<ClickEvent<Button>> deleteButtonClickListener, Button... buttons) {
		Athlete storedAthlete = AthleteRepository.findById(aFromList.getId());
		this.editable = !readOnly && AthleteEditAccess.card(this.editor, storedAthlete);
		this.setLiftResultChanged(false);
		this.startingWeightConfirmationRequired = false;

		FormLayout formLayout = new FormLayout();
		formLayout.setSizeFull();
		if (this.responsiveSteps != null) {
			formLayout.setResponsiveSteps(this.responsiveSteps);
		}
		setUpdatingResults(this.editable && AthleteEditAccess.resultsEditingByDefault(this.editor, storedAthlete));

		this.gridLayout = setupGrid();
		this.errorLabel = new Paragraph("initial");
		this.errorLabel.getStyle().set("font-size", "1.2rem");
		this.errorLabel.getStyle().set("white-space", "normal");
		this.errorLabel.getStyle().set("word-wrap", "break-word");
		this.errorLabel.getStyle().set("overflow-wrap", "break-word");
		this.errorLabel.getStyle().set("margin", "0");
		this.errorLabel.getStyle().set("max-width", "600px");
		this.errorLabel.setWidthFull();
		this.startingTotalInfoLabel = new Paragraph();
		this.startingTotalInfoLabel.setVisible(false);
		this.startingTotalInfoLabel.getClassNames().add("startingTotalInfoMessage");
		this.startingTotalInfoLabel.getStyle().set("font-size", "1.2rem");
		this.startingTotalInfoLabel.getStyle().set("white-space", "normal");
		this.startingTotalInfoLabel.getStyle().set("word-wrap", "break-word");
		this.startingTotalInfoLabel.getStyle().set("overflow-wrap", "break-word");
		this.startingTotalInfoLabel.getStyle().set("margin", "0");
		this.startingTotalInfoLabel.getStyle().set("max-width", "600px");
		this.startingTotalInfoLabel.setWidthFull();
		this.startingTotalDebtLabel = new Paragraph();
		this.startingTotalDebtLabel.setVisible(false);
		this.startingTotalDebtLabel.getClassNames().add("startingTotalDebtMessage");
		this.startingTotalDebtLabel.setWidthFull();
		VerticalLayout labelWrapper = new VerticalLayout(this.startingTotalInfoLabel, this.errorLabel,
		        this.startingTotalDebtLabel);
		labelWrapper.setPadding(false);
		labelWrapper.setSpacing(false);
		labelWrapper.setWidthFull();
		labelWrapper.getStyle().set("max-width", "600px");
		labelWrapper.getStyle().set("overflow-x", "hidden");
		labelWrapper.setJustifyContentMode(JustifyContentMode.CENTER);

		// We use a copy so that if the user cancels, we still have the original object.
		// This allows us to use the rich validation methods coded in the Athlete class
		// as opposed to tedious validations on the form fields using getValue().
		setEditedAthlete(new Athlete());

		// don't trust the athlete received as parameter. Fetch from database in case
		// the athlete was edited
		// on some other screen.
		if (aFromList instanceof PAthlete) {
			this.originalAthlete = ((PAthlete) aFromList)._getAthlete();
		} else {
			this.originalAthlete = aFromList;
		}
		Athlete aFromDb = AthleteRepository.findById(aFromList.getId());
		this.cardExtraTime = aFromDb != null && aFromDb.isExtraTime();
		this.concurrentEditCheck = ConcurrentEditCheck.open(aFromDb);
		Athlete.conditionalCopy(getEditedAthlete(), aFromDb, true, true, true);

		getEditedAthlete().setValidation(false); // turn off validation in the Athlete setters; binder will call
		                                         // the validation routines explicitly

		// logger.trace("aFromDb = {} {}", System.identityHashCode(aFromList), aFromList);
		// logger.trace("originalAthlete = {} {}", System.identityHashCode(originalAthlete),
		// originalAthlete.isValidation());
		// logger.trace("editedAthlete = {} {}", System.identityHashCode(getEditedAthlete()),
		// getEditedAthlete().isValidation());

		bindGridFields(operation);

		Component footerLayout = this.buildFooter(operation, getEditedAthlete(), cancelButtonClickListener,
		        updateButtonClickListener, deleteButtonClickListener, true);

		FormComponent mainLayout = new FormComponent(this.originalAthlete);
		if (!this.sharedEditor) {
			this.saveTask = new FormSaveTask(mainLayout);
		}
		mainLayout.add(formLayout);
		mainLayout.add(this.gridLayout);
		mainLayout.add(labelWrapper);
		mainLayout.add(footerLayout);
		this.gridLayout.setSizeFull();
		mainLayout.setFlexGrow(1, this.gridLayout);
		mainLayout.setHorizontalComponentAlignment(Alignment.END, footerLayout);
		mainLayout.setMargin(false);
		mainLayout.setPadding(false);

		getEditedAthlete().setValidation(true);
		getEditedAthlete().setStartingTotalViolation(false);
		getEditedAthlete().setCheckTiming(false);

		BinderValidationStatus<Athlete> initialValidationStatus = this.binder.validate();
		setErrorLabel(initialValidationStatus, false);
		updateStartingTotalRuleInfo();
		StringBuilder sb = getInitialErrors(initialValidationStatus);
		if (logger.isDebugEnabled()) {
			logger.debug("initial validation done field errors={} bean errors={}\n{}",
			        initialValidationStatus.getFieldValidationErrors().size(),
			        initialValidationStatus.getBeanValidationErrors().size(),
			        sb);
		}

		if (this.editable) {
			setFocus(getEditedAthlete(), initialValidationStatus.hasErrors());
		} else {
			this.binder.setReadOnly(true);
		}

		return mainLayout;
	}

	private void updateStartingTotalRuleInfo() {
		Athlete athlete = getEditedAthlete();
		int entryTotal = athlete.getEntryTotal();
		boolean hasError = this.errorLabel.getClassNames().contains("errorMessage")
		        || this.startingTotalDebtLabel.isVisible();
		if (hasError
		        || !Competition.getCurrent().isEffectiveEnforce20kgRule()
		        || entryTotal <= 0
		        || !athlete.getCleanJerk1ActualLift().isBlank()) {
			this.startingTotalInfoLabel.setVisible(false);
			this.errorLabel.setVisible(!this.startingTotalDebtLabel.isVisible());
			return;
		}
		if (!athlete.getSnatch1ActualLift().isBlank()) {
			int required = Integer.parseInt(athlete.getRequiredInitialAttempts());
			int minimumCleanJerk = required - athlete.getRequestedWeightForAttempt(1);
			if (minimumCleanJerk <= 0) {
				this.startingTotalInfoLabel.setVisible(false);
				this.errorLabel.setVisible(!this.startingTotalDebtLabel.isVisible());
				return;
			}
			String rule = Translator.translate(athlete.getStartingTotalRuleKey());
			this.startingTotalInfoLabel.getElement().setProperty("innerHTML",
			        HtmlSanitizer.sanitizeFormattedHtml(
			                Translator.translate("Card.MinimumCleanJerkForStartingTotal",
			                        rule, required, minimumCleanJerk)));
			this.startingTotalInfoLabel.setVisible(true);
			this.errorLabel.setVisible(false);
			return;
		}
		int canGoDown = -athlete.startingTotalDelta();
		if (canGoDown <= 0) {
			this.startingTotalInfoLabel.setVisible(false);
			this.errorLabel.setVisible(!this.startingTotalDebtLabel.isVisible());
			return;
		}
		int required = Integer.parseInt(athlete.getRequiredInitialAttempts());
		String rule = Translator.translate(athlete.getStartingTotalRuleKey());
		this.startingTotalInfoLabel.getElement().setProperty("innerHTML",
		        HtmlSanitizer.sanitizeFormattedHtml(
		                Translator.translate("Card.StartingWeightRuleInfo", rule, required, canGoDown)));
		this.startingTotalInfoLabel.setVisible(true);
		this.errorLabel.setVisible(false);
	}

	/**
	 * Special version because we use setBean instead of readBean
	 *
	 * @see app.owlcms.nui.crudui.OwlcmsCrudFormFactory#buildOperationButton(org.vaadin.crudui.crud.CrudOperation, java.lang.Object,
	 *      com.vaadin.flow.component.ComponentEventListener)
	 */
	@Override
	public Button buildOperationButton(CrudOperation operation, Athlete domainObject,
	        ComponentEventListener<ClickEvent<Button>> callBack) {
		if (callBack == null) {
			return null;
		}
		Button button = doBuildButton(operation);
		button.addClickListener((f) -> {
			this.acceptingStartingWeightViolation = this.startingWeightConfirmationRequired;
			try {
				performOperationAndCallback(operation, domainObject, callBack, isIgnoreErrors());
			} finally {
				this.acceptingStartingWeightViolation = false;
			}
			// the field value change listener will set the following to true if the user edits using the interface
			// already initialized correctly in the form, should not be reset here. see #
			// domainObject.setCheckTiming(false);
		});
		return button;
	}

	public Button buildAcceptChangeButton(CrudOperation operation, Athlete domainObject,
	        ComponentEventListener<ClickEvent<Button>> callBack) {
		if (callBack == null) {
			return null;
		}
		Button button = new Button(Translator.translate("AcceptChange"), new Icon(VaadinIcon.WARNING));
		button.getElement().setAttribute("theme", "primary contrast");
		button.getStyle().set("background-color", "#FFC107");
		button.getStyle().set("color", "#000000");
		button.addClickListener((f) -> {
			performOperationAndCallback(operation, domainObject, callBack, true);
		});
		// Do NOT add keyboard shortcut for this button
		return button;
	}

	/**
	 * @see app.owlcms.nui.shared.CustomFormFactory#delete(app.owlcms.data.athlete.Athlete)
	 */
	@Override
	public void delete(Athlete notUsed) {
		AthleteRepository.delete(this.originalAthlete);
	}

	/**
	 * @see app.owlcms.nui.shared.CustomFormFactory#findAll()
	 */
	@Override
	public Collection<Athlete> findAll() {
		throw new UnsupportedOperationException(); // should be called on the grid
	}

	/**
	 *
	 * @param validationStatus
	 * @return
	 */
	@Override
	public boolean setErrorLabel(BinderValidationStatus<?> validationStatus, boolean updateFieldStatus) {
		this.errorLabel.setVisible(true);

		String simpleName = this.getClass().getSimpleName();

		int nberrors = validationStatus.getFieldValidationErrors().size();
		boolean hasErrors = nberrors > 0;

		validationStatus.getBinder().getFields().forEach(f -> {
			ClassList fieldClasses = ((Component) f).getElement().getClassList();
			fieldClasses.set("error", false);
			// f.setReadOnly(hasErrors);
		});
		StringBuilder sb = new StringBuilder();
		TextField field = getErrors(validationStatus, sb);
		if (logger.isDebugEnabled()) {
			logger.debug("from {} {} field errors {} bean errors -- details {}",
			        LoggerUtils.whereFrom(),
			        validationStatus.getFieldValidationErrors().size(),
			        validationStatus.getBeanValidationErrors().size(), sb.toString());
		}

		if (!this.startingWeightConfirmationRequired || !validationStatus.getFieldValidationErrors().isEmpty()) {
			doSetErrorLabel(simpleName, sb);
		} else if (this.startingTotalDebtLabel.isVisible()) {
			this.errorLabel.setVisible(false);
		}
		if (!hasErrors) {
			resetReadOnlyFields();
		} else if (field != null) {
			field.focus();
		}
		return hasErrors;
	}

	/**
	 * @see app.owlcms.nui.shared.CustomFormFactory#update(app.owlcms.data.athlete.Athlete)
	 */
	@Override
	public Athlete update(Athlete athleteFromDb) {
		if (this.binder.validate().isOk()) {
			saveCard(a -> {}, true, isLiftResultChanged(), null, () -> {});
		}
		return this.originalAthlete;
	}

	@Override
	protected void performOperationAndCallback(CrudOperation operation, Athlete domainObject,
	        ComponentEventListener<ClickEvent<Button>> gridCallback, boolean ignoreErrors) {
		if (ignoreErrors) {
			domainObject.setValidation(false);
			this.binder.setFieldsValidationStatusChangeListenerEnabled(false);
			this.binder.setValidatorsDisabled(true);
			this.binder.writeBeanAsDraft(domainObject, true);
		} else {
			boolean validObject = false;
			try {
				validObject = this.binder.writeBeanIfValid(domainObject);
				setValid(validObject);
			} catch (Throwable e) {
				// panic mode to write the object.
				setValid(false);
				this.status = this.binder.validate();
				if (!this.status.hasErrors()) {
					domainObject.setValidation(false);
					this.binder.setFieldsValidationStatusChangeListenerEnabled(false);
					this.binder.setValidatorsDisabled(true);
					this.binder.writeBeanAsDraft(domainObject, true);
					logger.error("missing user interface validation: {}", e.getMessage());
				} else {
					logger.error("uncaught errors {}", dumpErrors(this.status));
				}
			}
		}
		if (ignoreErrors || isValid()) {
			if (operation == CrudOperation.ADD) {
				logger.debug("adding {} {}", System.identityHashCode(domainObject), domainObject);
				this.add(domainObject);
				gridCallback.onComponentEvent(this.operationTriggerEvent);
			} else if (operation == CrudOperation.UPDATE) {
				logger.debug("updating 	{}", domainObject);
				saveCard(a -> {}, !ignoreErrors, isLiftResultChanged(), null, () -> {
					// the form confirms updates: the card is also opened outside a grid
					NotificationUtils.saved();
					gridCallback.onComponentEvent(this.operationTriggerEvent);
				});
			} else if (operation == CrudOperation.DELETE) {
				logger.debug("deleting 	{}", domainObject);
				this.delete(domainObject);
				gridCallback.onComponentEvent(this.operationTriggerEvent);
			}
		} else {
			logger.debug("not valid {}", domainObject);
		}
	}

	private void adjustResultsFields(boolean readOnly) {
		setLiftResultClass(this.snatch1ActualLift);
		setLiftResultClass(this.snatch2ActualLift);
		setLiftResultClass(this.snatch3ActualLift);
		setLiftResultClass(this.cj1ActualLift);
		setLiftResultClass(this.cj2ActualLift);
		setLiftResultClass(this.cj3ActualLift);
	}

	private void atRowAndColumn(GridLayout gridLayout, Component component, int row, int column) {
		atRowAndColumn(gridLayout, component, row, column, RowAlign.CENTER, ColumnAlign.CENTER);
	}

	private void atRowAndColumn(GridLayout gridLayout, Component component, int row, int column, RowAlign ra,
	        ColumnAlign ca) {
		gridLayout.add(component);
		gridLayout.setRowAndColumn(component, new Int(row), new Int(column), new Int(row), new Int(column));
		gridLayout.setRowAlign(component, ra);
		gridLayout.setColumnAlign(component, ca);
		component.getElement().getStyle().set("width", "6em");
		if (component instanceof TextField) {
			TextField textField = (TextField) component;
			this.textfields[row - 1][column - 1] = textField;
		}
		// if (component instanceof Focusable) {
		// ((Focusable<?>)component).setTabIndex(-1);
		// }
		if (component instanceof HasValue) {
			component.setId((row - 1) + "_" + (column - 1));
		}
	}

	/**
	 * @param operation
	 * @param operation
	 * @param gridLayout
	 */
	private Binder<Athlete> bindGridFields(CrudOperation operation) {
		this.binder = buildBinder(null, getEditedAthlete());
		this.binder.setValidatorsDisabled(true);

		this.snatch1Declaration = createPositiveWeightField(DECLARATION, SNATCH1);
		this.binder.forField(this.snatch1Declaration)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateSnatch1Declaration(v),
		                        (s) -> doSetErrorLabel(s, this.snatch1Declaration)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.snatch1Declaration, this.snatch1ActualLift);
		        })
		        .bind(Athlete::getSnatch1Declaration, Athlete::setSnatch1Declaration);
		atRowAndColumn(this.gridLayout, this.snatch1Declaration, DECLARATION, SNATCH1);

		this.snatch1Change1 = createPositiveWeightField(CHANGE1, SNATCH1);
		this.binder.forField(this.snatch1Change1)
		        .withValidator(ValidationUtils
		                .checkUsingException(v -> isIgnoreErrors() || getEditedAthlete().validateSnatch1Change1(v),
		                        (s) -> doSetErrorLabel(s, this.snatch1Change1)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.snatch1Change1, this.snatch1ActualLift);
		        })
		        .bind(Athlete::getSnatch1Change1, Athlete::setSnatch1Change1);
		atRowAndColumn(this.gridLayout, this.snatch1Change1, CHANGE1, SNATCH1);

		this.snatch1Change2 = createPositiveWeightField(CHANGE2, SNATCH1);
		this.binder.forField(this.snatch1Change2)
		        .withValidator(ValidationUtils
		                .checkUsingException(v -> isIgnoreErrors() || getEditedAthlete().validateSnatch1Change2(v),
		                        (s) -> doSetErrorLabel(s, this.snatch1Change2)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.snatch1Change2, this.snatch1ActualLift);
		        })
		        .bind(Athlete::getSnatch1Change2, Athlete::setSnatch1Change2);
		atRowAndColumn(this.gridLayout, this.snatch1Change2, CHANGE2, SNATCH1);

		this.snatch1ActualLift = createActualWeightField(ACTUAL, SNATCH1);
		this.binder.forField(this.snatch1ActualLift)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || (getEditedAthlete().validateSnatch1ActualLift(v)
		                                && getEditedAthlete().validateClearedLift(0, v)),
		                        (s) -> doSetErrorLabel(s, this.snatch1ActualLift)))
		        .withValidator(ValidationUtils.checkUsingException(v -> setAutomaticProgressions(getEditedAthlete())))
		        .withValidationStatusHandler(status -> setActualLiftClass(status))
		        .bind(Athlete::getSnatch1ActualLift, Athlete::setSnatch1ActualLift);
		atRowAndColumn(this.gridLayout, this.snatch1ActualLift, ACTUAL, SNATCH1);

		this.snatch2AutomaticProgression = createAthleteCardTextField();
		this.snatch2AutomaticProgression.setReadOnly(true);
		this.snatch2AutomaticProgression.setTabIndex(-1);
		this.binder.forField(this.snatch2AutomaticProgression).bind(Athlete::getSnatch2AutomaticProgression,
		        Athlete::setSnatch2AutomaticProgression);
		atRowAndColumn(this.gridLayout, this.snatch2AutomaticProgression, AUTOMATIC, SNATCH2);

		this.snatch2Declaration = createPositiveWeightField(DECLARATION, SNATCH2);
		this.binder.forField(this.snatch2Declaration)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateSnatch2Declaration(v),
		                        (s) -> doSetErrorLabel(s, this.snatch2Declaration)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.snatch2Declaration, this.snatch2ActualLift);
		        })
		        .bind(Athlete::getSnatch2Declaration, Athlete::setSnatch2Declaration);
		atRowAndColumn(this.gridLayout, this.snatch2Declaration, DECLARATION, SNATCH2);

		this.snatch2Change1 = createPositiveWeightField(CHANGE1, SNATCH2);
		this.binder.forField(this.snatch2Change1)
		        .withValidator(ValidationUtils
		                .checkUsingException(v -> isIgnoreErrors() || getEditedAthlete().validateSnatch2Change1(v),
		                        (s) -> doSetErrorLabel(s, this.snatch2Change1)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.snatch2Change1, this.snatch2ActualLift);
		        })
		        .bind(Athlete::getSnatch2Change1, Athlete::setSnatch2Change1);
		atRowAndColumn(this.gridLayout, this.snatch2Change1, CHANGE1, SNATCH2);

		this.snatch2Change2 = createPositiveWeightField(CHANGE2, SNATCH2);
		this.binder.forField(this.snatch2Change2)
		        .withValidator(ValidationUtils
		                .checkUsingException(v -> isIgnoreErrors() || getEditedAthlete().validateSnatch2Change2(v),
		                        (s) -> doSetErrorLabel(s, this.snatch2Change2)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.snatch2Change2, this.snatch2ActualLift);
		        })
		        .bind(Athlete::getSnatch2Change2, Athlete::setSnatch2Change2);
		atRowAndColumn(this.gridLayout, this.snatch2Change2, CHANGE2, SNATCH2);

		this.snatch2ActualLift = createActualWeightField(ACTUAL, SNATCH2);
		this.binder.forField(this.snatch2ActualLift)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || (getEditedAthlete().validateSnatch2ActualLift(v)
		                                && getEditedAthlete().validateClearedLift(1, v)),
		                        (s) -> doSetErrorLabel(s, this.snatch2ActualLift)))
		        .withValidator(ValidationUtils.checkUsingException(v -> setAutomaticProgressions(getEditedAthlete())))
		        .withValidationStatusHandler(status -> setActualLiftClass(status))
		        .bind(Athlete::getSnatch2ActualLift, Athlete::setSnatch2ActualLift);
		atRowAndColumn(this.gridLayout, this.snatch2ActualLift, ACTUAL, SNATCH2);

		this.snatch3AutomaticProgression = createAthleteCardTextField();
		this.snatch3AutomaticProgression.setReadOnly(true);
		this.snatch3AutomaticProgression.setTabIndex(-1);
		this.binder.forField(this.snatch3AutomaticProgression).bind(Athlete::getSnatch3AutomaticProgression,
		        Athlete::setSnatch3AutomaticProgression);
		atRowAndColumn(this.gridLayout, this.snatch3AutomaticProgression, AUTOMATIC, SNATCH3);

		this.snatch3Declaration = createPositiveWeightField(DECLARATION, SNATCH3);
		this.binder.forField(this.snatch3Declaration)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateSnatch3Declaration(v),
		                        (s) -> doSetErrorLabel(s, this.snatch3Declaration)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.snatch3Declaration, this.snatch3ActualLift);
		        }).bind(Athlete::getSnatch3Declaration, Athlete::setSnatch3Declaration);
		atRowAndColumn(this.gridLayout, this.snatch3Declaration, DECLARATION, SNATCH3);

		this.snatch3Change1 = createPositiveWeightField(CHANGE1, SNATCH3);
		this.binder.forField(this.snatch3Change1)
		        .withValidator(ValidationUtils
		                .checkUsingException(v -> isIgnoreErrors() || getEditedAthlete().validateSnatch3Change1(v),
		                        (s) -> doSetErrorLabel(s, this.snatch3Change1)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.snatch3Change1, this.snatch3ActualLift);
		        }).bind(Athlete::getSnatch3Change1, Athlete::setSnatch3Change1);
		atRowAndColumn(this.gridLayout, this.snatch3Change1, CHANGE1, SNATCH3);

		this.snatch3Change2 = createPositiveWeightField(CHANGE2, SNATCH3);
		this.binder.forField(this.snatch3Change2)
		        .withValidator(ValidationUtils
		                .checkUsingException(v -> isIgnoreErrors() || getEditedAthlete().validateSnatch3Change2(v),
		                        (s) -> doSetErrorLabel(s, this.snatch3Change2)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.snatch3Change2, this.snatch3ActualLift);
		        })
		        .bind(Athlete::getSnatch3Change2, Athlete::setSnatch3Change2);
		atRowAndColumn(this.gridLayout, this.snatch3Change2, CHANGE2, SNATCH3);

		this.snatch3ActualLift = createActualWeightField(ACTUAL, SNATCH3);
		this.binder.forField(this.snatch3ActualLift)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || (getEditedAthlete().validateSnatch3ActualLift(v)
		                                && getEditedAthlete().validateClearedLift(2, v)),
		                        (s) -> doSetErrorLabel(s, this.snatch3ActualLift)))
		        .withValidationStatusHandler(status -> setActualLiftClass(status))
		        .bind(Athlete::getSnatch3ActualLift, Athlete::setSnatch3ActualLift);
		atRowAndColumn(this.gridLayout, this.snatch3ActualLift, ACTUAL, SNATCH3);

		this.cj1Declaration = createPositiveWeightField(DECLARATION, CJ1);
		this.binder.forField(this.cj1Declaration)
		        .withValidator(
		                ValidationUtils.checkUsingException2(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateCleanJerk1Declaration(v),
		                        (s) -> doSetErrorLabel(s, this.cj1Declaration)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.cj1Declaration, this.cj1ActualLift);
		        })
		        .bind(Athlete::getCleanJerk1Declaration, Athlete::setCleanJerk1Declaration);
		atRowAndColumn(this.gridLayout, this.cj1Declaration, DECLARATION, CJ1);

		this.cj1Change1 = createPositiveWeightField(CHANGE1, CJ1);
		this.binder.forField(this.cj1Change1)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateCleanJerk1Change1(v),
		                        (s) -> doSetErrorLabel(s, this.cj1Change1)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.cj1Change1, this.cj1ActualLift);
		        }).bind(Athlete::getCleanJerk1Change1, Athlete::setCleanJerk1Change1);
		atRowAndColumn(this.gridLayout, this.cj1Change1, CHANGE1, CJ1);

		this.cj1Change2 = createPositiveWeightField(CHANGE2, CJ1);
		this.binder.forField(this.cj1Change2)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateCleanJerk1Change2(v),
		                        (s) -> doSetErrorLabel(s, this.cj1Change2)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.cj1Change2, this.cj1ActualLift);
		        }).bind(Athlete::getCleanJerk1Change2, Athlete::setCleanJerk1Change2);
		atRowAndColumn(this.gridLayout, this.cj1Change2, CHANGE2, CJ1);

		this.cj1ActualLift = createActualWeightField(ACTUAL, CJ1);
		this.binder.forField(this.cj1ActualLift)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || (getEditedAthlete().validateCleanJerk1ActualLift(v)
		                                && getEditedAthlete().validateClearedLift(3, v)),
		                        (s) -> doSetErrorLabel(s, this.cj1ActualLift)))
		        .withValidator(ValidationUtils.checkUsingException(v -> setAutomaticProgressions(getEditedAthlete())))
		        .withValidationStatusHandler(status -> setActualLiftClass(status))
		        .bind(Athlete::getCleanJerk1ActualLift, Athlete::setCleanJerk1ActualLift);
		atRowAndColumn(this.gridLayout, this.cj1ActualLift, ACTUAL, CJ1);

		this.cj2AutomaticProgression = createAthleteCardTextField();
		this.cj2AutomaticProgression.setReadOnly(true);
		this.cj2AutomaticProgression.setTabIndex(-1);
		this.binder.forField(this.cj2AutomaticProgression).bind(Athlete::getCleanJerk2AutomaticProgression,
		        Athlete::setCleanJerk2AutomaticProgression);
		atRowAndColumn(this.gridLayout, this.cj2AutomaticProgression, AUTOMATIC, CJ2);

		this.cj2Declaration = createPositiveWeightField(DECLARATION, CJ2);
		this.binder.forField(this.cj2Declaration)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateCleanJerk2Declaration(v),
		                        (s) -> doSetErrorLabel(s, this.cj2Declaration)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.cj2Declaration, this.cj2ActualLift);
		        }).bind(Athlete::getCleanJerk2Declaration, Athlete::setCleanJerk2Declaration);
		atRowAndColumn(this.gridLayout, this.cj2Declaration, DECLARATION, CJ2);

		this.cj2Change1 = createPositiveWeightField(CHANGE1, CJ2);
		this.binder.forField(this.cj2Change1)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateCleanJerk2Change1(v),
		                        (s) -> doSetErrorLabel(s, this.cj2Change1)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.cj2Change1, this.cj2ActualLift);
		        }).bind(Athlete::getCleanJerk2Change1, Athlete::setCleanJerk2Change1);
		atRowAndColumn(this.gridLayout, this.cj2Change1, CHANGE1, CJ2);

		this.cj2Change2 = createPositiveWeightField(CHANGE2, CJ2);
		this.binder.forField(this.cj2Change2)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateCleanJerk2Change2(v),
		                        (s) -> doSetErrorLabel(s, this.cj2Change2)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.cj2Change2, this.cj2ActualLift);
		        }).bind(Athlete::getCleanJerk2Change2, Athlete::setCleanJerk2Change2);
		atRowAndColumn(this.gridLayout, this.cj2Change2, CHANGE2, CJ2);

		this.cj2ActualLift = createActualWeightField(ACTUAL, CJ2);
		this.binder.forField(this.cj2ActualLift)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || (getEditedAthlete().validateCleanJerk2ActualLift(v)
		                                && getEditedAthlete().validateClearedLift(4, v)),
		                        (s) -> doSetErrorLabel(s, this.cj2ActualLift)))
		        .withValidator(ValidationUtils.checkUsingException(v -> setAutomaticProgressions(getEditedAthlete())))
		        .withValidationStatusHandler(status -> setActualLiftClass(status))
		        .bind(Athlete::getCleanJerk2ActualLift, Athlete::setCleanJerk2ActualLift);
		atRowAndColumn(this.gridLayout, this.cj2ActualLift, ACTUAL, CJ2);

		this.cj3AutomaticProgression = createAthleteCardTextField();
		this.cj3AutomaticProgression.setReadOnly(true);
		this.cj3AutomaticProgression.setTabIndex(-1);
		this.binder.forField(this.cj3AutomaticProgression).bind(Athlete::getCleanJerk3AutomaticProgression,
		        Athlete::setCleanJerk3AutomaticProgression);
		atRowAndColumn(this.gridLayout, this.cj3AutomaticProgression, AUTOMATIC, CJ3);

		this.cj3Declaration = createPositiveWeightField(DECLARATION, CJ3);
		this.binder.forField(this.cj3Declaration)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateCleanJerk3Declaration(v),
		                        (s) -> doSetErrorLabel(s, this.cj3Declaration)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.cj3Declaration, this.cj3ActualLift);
		        })
		        .bind(Athlete::getCleanJerk3Declaration, Athlete::setCleanJerk3Declaration);
		atRowAndColumn(this.gridLayout, this.cj3Declaration, DECLARATION, CJ3);

		this.cj3Change1 = createPositiveWeightField(CHANGE1, CJ3);
		this.binder.forField(this.cj3Change1)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateCleanJerk3Change1(v),
		                        (s) -> doSetErrorLabel(s, this.cj3Change1)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.cj3Change1, this.cj3ActualLift);
		        })
		        .bind(Athlete::getCleanJerk3Change1, Athlete::setCleanJerk3Change1);
		atRowAndColumn(this.gridLayout, this.cj3Change1, CHANGE1, CJ3);

		this.cj3Change2 = createPositiveWeightField(CHANGE2, CJ3);
		this.binder.forField(this.cj3Change2)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || getEditedAthlete().validateCleanJerk3Change2(v),
		                        (s) -> doSetErrorLabel(s, this.cj3Change2)))
		        .withValidationStatusHandler(status -> {
			        checkErrorsAndWithdrawl(status, this.cj3Change2, this.cj3ActualLift);
		        })
		        .bind(Athlete::getCleanJerk3Change2, Athlete::setCleanJerk3Change2);
		atRowAndColumn(this.gridLayout, this.cj3Change2, CHANGE2, CJ3);

		this.cj3ActualLift = createActualWeightField(ACTUAL, CJ3);
		this.binder.forField(this.cj3ActualLift)
		        .withValidator(
		                ValidationUtils.checkUsingException(
		                        v -> isIgnoreErrors() || (getEditedAthlete().validateCleanJerk3ActualLift(v)
		                                && getEditedAthlete().validateClearedLift(5, v)),
		                        (s) -> doSetErrorLabel(s, this.cj3ActualLift)))
		        .withValidationStatusHandler(status -> setActualLiftClass(status))
		        .bind(Athlete::getCleanJerk3ActualLift, Athlete::setCleanJerk3ActualLift);
		atRowAndColumn(this.gridLayout, this.cj3ActualLift, ACTUAL, CJ3);

		if (Competition.getCurrent().isCustomScore()) {
			TextField custom = createPositiveWeightField(CUSTOM, CJ3);
			this.binder.forField(custom)
			        .withNullRepresentation("")
			        .withConverter(new StringToDoubleConverter(0.0D, Translator.translate("NumberExpected")))
			        .bind(Athlete::getCustomScore, Athlete::setCustomScore);
			atRowAndColumn(this.gridLayout, custom, CUSTOM, CJ3);
		}

		this.binder.withValidator((a, v) -> {
			int missingKg = getEditedAthlete().startingTotalDelta();
			if (getEditedAthlete().hasStartingTotalDebt()) {
				doSetErrorLabel("binder-level", (StringBuilder) null);
				showStartingTotalDebt(missingKg);
				if (!this.errorLabel.getClassNames().contains("errorMessage")) {
					setStartingWeightConfirmationControls();
				}
				return ValidationResult.ok();
			}
			clearStartingTotalDebt();
			ValidationResult vr = ValidationUtils
			        .checkUsingException(u -> getEditedAthlete().validateStartingTotalsRule()).apply(a, v);
			logger.debug("binder-level validation! error={} {}", vr.isError(),
			        vr.isError() ? vr.getErrorMessage() : "");
			if (vr.isError()) {
				if (this.acceptingStartingWeightViolation) {
					this.startingWeightConfirmationRequired = false;
					return ValidationResult.ok();
				}
				showStartingWeightDeclarationViolation();
				doSetStartingWeightError(vr.getErrorMessage());
			} else {
				this.startingWeightConfirmationRequired = false;
				doSetErrorLabel("binder-level", (StringBuilder) null);
			}
			return vr;
		});

		// use setBean so that changes are immediately reflected to the working copy
		// otherwise the changes are only visible in the fields, and the validation
		// routines in the
		// Athlete class don't work
		this.binder.setBean(getEditedAthlete());

		for (int i = SNATCH1; i <= CJ3; i++) {
			this.textfields[ACTUAL - 1][i - 1].addValueChangeListener(e -> setLiftResultChanged(true));
		}

		if (!isUpdatingResults()) {
			adjustResultsFields(true);
		}
		setFocus(getEditedAthlete());
		this.binder.setValidatorsDisabled(false);
		return this.binder;
	}

	private void clearStartingTotalDebt() {
		this.startingTotalDebtLabel.setVisible(false);
		this.snatch1Declaration.getClassNames().set("startingTotalDebtField", false);
		this.cj1Declaration.getClassNames().set("startingTotalDebtField", false);
		this.snatch1Change1.getClassNames().set("startingTotalDebtField", false);
		this.snatch1Change2.getClassNames().set("startingTotalDebtField", false);
		this.cj1Change1.getClassNames().set("startingTotalDebtField", false);
		this.cj1Change2.getClassNames().set("startingTotalDebtField", false);
		this.cj1Change1.getClassNames().set("startingTotalDebtUrgent", false);
		this.cj1Change2.getClassNames().set("startingTotalDebtUrgent", false);
	}

	private void showStartingWeightDeclarationViolation() {
		if (getEditedAthlete().getSnatch1ActualLift().isBlank()) {
			this.snatch1Declaration.getClassNames().set("startingTotalDebtField", true);
		}
		this.cj1Declaration.getClassNames().set("startingTotalDebtField", true);
	}

	private void showStartingTotalDebt(int missingKg) {
		clearStartingTotalDebt();
		Athlete athlete = getEditedAthlete();
		if (!athlete.getCleanJerk1ActualLift().isBlank()) {
			return;
		}
		boolean errorPending = this.errorLabel.getClassNames().contains("errorMessage");
		this.errorLabel.setVisible(errorPending);
		this.startingTotalInfoLabel.setVisible(false);
		boolean snatch1Done = !athlete.getSnatch1ActualLift().isBlank();
		boolean snatchDone = athlete.getSnatchAttemptsDone() >= 3;
		String rule = Translator.translate(athlete.getStartingTotalRuleKey());
		String message;
		if (snatch1Done) {
			int requiredCleanJerk = athlete.getRequiredCleanJerkForStartingTotal();
			message = Translator.translate(
			        "RuleViolation.StartingWeightDebtCleanJerk", rule, missingKg, requiredCleanJerk);
		} else {
			message = Translator.translate("RuleViolation.StartingWeightDebt", rule, missingKg);
		}
		this.startingTotalDebtLabel.getElement().setProperty("innerHTML",
		        HtmlSanitizer.sanitizeFormattedHtml(message));
		this.startingTotalDebtLabel.setVisible(!errorPending);
		if (!snatch1Done) {
			firstAvailableChange(athlete.getSnatch1Change1(), this.snatch1Change1,
			        athlete.getSnatch1Change2(), this.snatch1Change2)
			        .getClassNames().set("startingTotalDebtField", true);
		}
		TextField cleanJerkChange = firstAvailableChange(athlete.getCleanJerk1Change1(), this.cj1Change1,
		        athlete.getCleanJerk1Change2(), this.cj1Change2);
		cleanJerkChange.getClassNames().set("startingTotalDebtField", true);
		cleanJerkChange.getClassNames().set("startingTotalDebtUrgent", snatchDone);
	}

	private TextField firstAvailableChange(String change1Value, TextField change1Field, String change2Value,
	        TextField change2Field) {
		return change1Value.isBlank() ? change1Field : change2Field;
	}

	private Checkbox buildAllowResultsEditingCheckbox() {
		Checkbox checkbox = new Checkbox(Translator.translate("AllowResultsEditing"));
		checkbox.getStyle().set("margin-left", CHECKBOX_MARGIN);
		this.binder.forField(checkbox).bind((a) -> isUpdatingResults(), (a, readonly) -> {
			setUpdatingResults(readonly);
			adjustResultsFields(readonly);
		});
		return checkbox;
	}

	private Checkbox buildForcedCurrentCheckbox() {
		Checkbox checkbox = new Checkbox(Translator.translate("ForcedAsCurrent"));
		checkbox.getStyle().set("margin-left", CHECKBOX_MARGIN);
		this.binder.forField(checkbox).bind(Athlete::isForcedAsCurrent, Athlete::setForcedAsCurrent);
		return checkbox;
	}

	private Component buildWithdrawButtons() {
		Integer attemptsDone = getEditedAthlete().getAttemptsDone();
		VerticalLayout vl = new VerticalLayout();

		Button snatchWithdrawalButton = new Button(Translator.translate("SnatchWithdrawal"),
		        new Icon(VaadinIcon.SIGN_OUT),
		        (e) -> saveCard(Athlete::withdrawFromSnatch, false, true, "SnatchWithdrawalNotification", () -> {}));
		snatchWithdrawalButton.getElement().setAttribute("theme", "error");
		snatchWithdrawalButton.setWidth("200px");

		Button withdrawalButton = new Button(Translator.translate("Withdrawal"),
		        new Icon(VaadinIcon.SIGN_OUT),
		        (e) -> saveCard(Athlete::withdraw, false, true, "FullWithdrawalNotification", () -> {}));
		withdrawalButton.getElement().setAttribute("theme", "error");
		withdrawalButton.setWidth("200px");

		if (attemptsDone < 3) {
			vl.add(snatchWithdrawalButton, withdrawalButton);
		} else {
			vl.add(withdrawalButton);
		}

		vl.setSizeUndefined();
		vl.setPadding(false);
		vl.setMargin(false);
		vl.setSpacing(true);
		return vl;
	}

	private void checkErrorsAndWithdrawl(BindingValidationStatus<?> status, TextField field,
	        TextField lift) {
		getFieldErrors(field, status);
		if (!status.isError()) {
			field.getElement().getClassList().set("error", false);
			field.setInvalid(false);
			if (field.getValue() != null) {
				// logger.debug("field {} = {}", field.getId().get(), field.getValue());
				if (field.getValue().contentEquals("0")) {
					lift.setValue("0");
					setFocus(getEditedAthlete());
				}
			}
		}
	}

	private TextField createActualWeightField(int row, int col) {
		TextField tf = createAthleteCardTextField();
		tf.setPattern("^[-]{0,1}\\d*$");
		tf.setAllowedCharPattern("[0-9-]");
		tf.setValueChangeMode(ValueChangeMode.ON_CHANGE);

		tf.addValueChangeListener(e -> {
			if (e.isFromClient()) {
				setFocus(getEditedAthlete());
			}
		});
		return tf;
	}

	private TextField createPositiveWeightField(int row, int col) {
		TextField tf = createAthleteCardTextField();
		tf.setPattern("^(350|3[0-4][0-9]|2[0-9]{2}|1[0-9]{2}|[1-9][0-9]?|0)$");
		tf.setMaxLength(3);
		tf.setAllowedCharPattern("[0-9]");
		tf.setValueChangeMode(ValueChangeMode.ON_CHANGE);
		tf.addValueChangeListener(e -> {
			if (e.isFromClient()) {
				setFocus(getEditedAthlete());
				tf.focus();
			}
		});
		return tf;
	}

	private TextField createAthleteCardTextField() {
		TextField tf = new TextField();
		tf.setAutocomplete(Autocomplete.OFF);
		// must be registered before the binder's listener so that validating a user edit checks timing
		tf.addValueChangeListener(e -> {
			if (e.isFromClient()) {
				getEditedAthlete().setCheckTiming(true);
			}
		});
		return tf;
	}

	private void doSetErrorLabel(String simpleName, StringBuilder sb) {
		if (sb != null && sb.length() > 0) {
			this.startingWeightConfirmationRequired = false;
			String message = sb.toString();
			logger.debug("{} setting message {}", simpleName, message);
			this.errorLabel.setVisible(true);
			this.errorLabel.getElement().setProperty("innerHTML",
			        "\u26A0 " + HtmlSanitizer.sanitizeFormattedHtml(message));
			this.errorLabel.getClassNames().set("errorMessage", true);
			this.startingTotalDebtLabel.setVisible(false);
			// Show Accept Change button, hide normal Update button
			if (this.operationButton != null && this.acceptChangeButton != null) {
				this.operationButton.setVisible(false);
				setOperationButtonWarningStyle(false);
				this.acceptChangeButton.setVisible(true);
			}
			setOperationShortcutEnabled(false);
			this.origin.setDialogCloseOnOutsideClick(false);
			// Change cancel to "Reject Change" with error theme
			if (this.cancelButton != null) {
				this.cancelButton.setText(Translator.translate("RejectChange"));
				this.cancelButton.getElement().setAttribute("theme", "primary error");
			}
		} else {
			logger.debug("{} setting EMPTY", simpleName);
			if (hasAnyInvalidField()) {
				// a field-level error is still pending; keep its message and the Accept/Reject buttons
				return;
			}
			this.errorLabel.setVisible(!this.startingTotalDebtLabel.isVisible());
			this.errorLabel.getElement().setProperty("innerHTML", "&nbsp;");
			this.errorLabel.getClassNames().clear();
			// Show normal Update button, hide Accept Change button
			if (this.operationButton != null && this.acceptChangeButton != null) {
				this.operationButton.setVisible(true);
				setOperationButtonWarningStyle(false);
				this.acceptChangeButton.setVisible(false);
			}
			setOperationShortcutEnabled(true);
			this.origin.setDialogCloseOnOutsideClick(true);
			// Restore cancel button to normal
			if (this.cancelButton != null) {
				this.cancelButton.setText(Translator.translate("Cancel"));
				this.cancelButton.getElement().removeAttribute("theme");
			}
		}
		updateStartingTotalRuleInfo();
		// Ensure focus markers reflect the presence of errors (no yellow when error)
		setFocus(getEditedAthlete(), sb != null && sb.length() > 0);
	}

	private void doSetErrorLabel(String message, TextField field) {
		if (message != null && !message.isBlank()) {
			this.startingWeightConfirmationRequired = false;
			logger.debug("{} setting message {}", message);
			this.errorLabel.setVisible(true);
			this.errorLabel.getElement().setProperty("innerHTML", HtmlSanitizer.sanitizeFormattedHtml(message));
			this.errorLabel.getClassNames().set("errorMessage", true);
			this.startingTotalDebtLabel.setVisible(false);
			field.getElement().getClassList().set("error", true);
			field.setInvalid(true);
			// Show Accept Change button, hide normal Update button
			if (this.operationButton != null && this.acceptChangeButton != null) {
				this.operationButton.setVisible(false);
				setOperationButtonWarningStyle(false);
				this.acceptChangeButton.setVisible(true);
			}
			setOperationShortcutEnabled(false);
			this.origin.setDialogCloseOnOutsideClick(false);
			// Change cancel to "Reject Change" with error theme
			if (this.cancelButton != null) {
				this.cancelButton.setText(Translator.translate("RejectChange"));
				this.cancelButton.getElement().setAttribute("theme", "primary error");
			}
		} else {
			logger.debug("{} setting EMPTY");
			field.getElement().getClassList().set("error", false);
			field.setInvalid(false);
			if (hasAnyInvalidField()) {
				return;
			}
			this.errorLabel.setVisible(!this.startingTotalDebtLabel.isVisible());
			this.errorLabel.getElement().setProperty("innerHTML", "&nbsp;");
			this.errorLabel.getClassNames().clear();
			// Show normal Update button, hide Accept Change button
			if (this.operationButton != null && this.acceptChangeButton != null) {
				this.operationButton.setVisible(true);
				setOperationButtonWarningStyle(false);
				this.acceptChangeButton.setVisible(false);
			}
			setOperationShortcutEnabled(true);
			this.origin.setDialogCloseOnOutsideClick(true);
			// Restore cancel button to normal
			if (this.cancelButton != null) {
				this.cancelButton.setText(Translator.translate("Cancel"));
				this.cancelButton.getElement().removeAttribute("theme");
			}
		}
		updateStartingTotalRuleInfo();
		resetReadOnlyFields();
		// Ensure focus markers reflect the presence of errors (no yellow when error)
		setFocus(getEditedAthlete(), message != null && !message.isBlank());
	}

	private boolean hasAnyInvalidField() {
		for (int i = 0; i < this.textfields.length; i++) {
			for (int j = 0; j < this.textfields[i].length; j++) {
				TextField tf = this.textfields[i][j];
				if (tf != null && (tf.isInvalid() || tf.getElement().getClassList().contains("error"))) {
					return true;
				}
			}
		}
		return false;
	}

	private void doSetStartingWeightError(String message) {
		this.errorLabel.setVisible(true);
		this.errorLabel.getElement().setProperty("innerHTML",
		        "\u26A0 " + HtmlSanitizer.sanitizeFormattedHtml(message));
		this.errorLabel.getClassNames().set("errorMessage", true);
		this.startingTotalDebtLabel.setVisible(false);
		this.startingTotalInfoLabel.setVisible(false);
		setStartingWeightConfirmationControls();
		setFocus(getEditedAthlete(), true);
	}

	private void setStartingWeightConfirmationControls() {
		this.startingWeightConfirmationRequired = true;
		if (this.operationButton != null && this.acceptChangeButton != null) {
			this.operationButton.setVisible(true);
			setOperationButtonWarningStyle(true);
			this.acceptChangeButton.setVisible(false);
		}
		setOperationShortcutEnabled(false);
		this.origin.setDialogCloseOnOutsideClick(false);
		if (this.cancelButton != null) {
			this.cancelButton.setText(Translator.translate("Cancel"));
			this.cancelButton.getElement().removeAttribute("theme");
		}
	}

	private void setOperationShortcutEnabled(boolean enabled) {
		this.operationShortcutEnabled = enabled;
	}

	private void setOperationButtonWarningStyle(boolean warning) {
		if (this.operationButton == null) {
			return;
		}
		if (warning) {
			this.operationButton.setIcon(new Icon(VaadinIcon.WARNING));
			this.operationButton.getElement().setAttribute("theme", "primary contrast");
			this.operationButton.getStyle().set("background-color", "#FFC107");
			this.operationButton.getStyle().set("color", "#000000");
		} else {
			this.operationButton.setIcon(this.operationButtonIcon);
			if (this.operationButtonTheme == null) {
				this.operationButton.getElement().removeAttribute("theme");
			} else {
				this.operationButton.getElement().setAttribute("theme", this.operationButtonTheme);
			}
			this.operationButton.getStyle().remove("background-color");
			this.operationButton.getStyle().remove("color");
		}
	}

	/**
	 * Update the original athlete so that the lifting order picks up the change.
	 */
	private void saveCard(Consumer<Athlete> mutation, boolean validate, boolean resultChanged, String notificationKey,
	        Runnable completed) {
		Athlete values = new Athlete();
		Athlete.conditionalCopy(values, getEditedAthlete(), true, true, true, false);
		values.setValidation(false);
		Object eventOrigin = getOrigin();
		AuditActor actor = AuditActor.capture(this.editor, this.auditOrigin);
		boolean accepting = this.acceptingStartingWeightViolation;
		ConcurrentEditDialog.saveUnlessConflicting(this.saveTask, this.concurrentEditCheck, values,
		        this.originalAthlete.getDisplayFullName(), () -> !validate || validateCard(accepting), fop -> {
			        Athlete current = AthleteRepository.findById(values.getId());
			        if (!this.editable) {
				        throw new SecurityException("Athlete card is read-only");
			        }
			        AthleteEditAccess.requireCard(this.editor, current);
			        if (this.sharedEditor && !this.allowSessionInProgress
			                && RegistrationEditCheck.requiresMetadataForm(current)) {
				        throw new IllegalStateException("The athlete's session is in progress");
			        }
			        Integer[] resultsBefore = RecordsRebuild.results(current);
			        AthleteCardValues.copyTo(values, current);
			        mutation.accept(current);
			        if (validate && !accepting) {
				        current.validateStartingTotalsRule();
			        }
			        Athlete saved = AthleteRepository.saveNoMetadata(current, FopAudit.clockSnapshot(fop));
			        AthleteCardValues.copyTo(saved, values);
			        // Keep the originating operational object current without submitting its old registration copy.
			        Athlete.conditionalCopy(this.originalAthlete, saved, true, true, true);
			        if (fop != null) {
				        if (notificationKey != null) {
					        fop.pushOutUIEvent(new UIEvent.Notification(saved, this, Notification.Level.WARNING,
					                notificationKey, 5000, fop, saved.getDisplayFullName()));
				        }
				        fop.fopEventPost(new FOPEvent.WeightChange(eventOrigin, this.originalAthlete, resultChanged), actor);
			        }
			        if (RecordsRebuild.goodLiftChanged(resultsBefore, RecordsRebuild.results(saved))) {
				        RecordsRebuild.request(fop, "athlete card correction for " + saved.getShortName());
			        }
		        }, () -> {
			        if (this.sharedEditor) {
				        Athlete.conditionalCopy(getEditedAthlete(), this.originalAthlete, true, true, true);
				        this.binder.setBean(getEditedAthlete());
				        this.cardSaved.run();
			        } else {
				        this.origin.closeDialog();
			        }
			        completed.run();
		        }, () -> {
			        if (this.sharedEditor) {
				        this.cardDiscarded.run();
			        } else {
				        this.origin.closeDialog();
			        }
		        }, e -> showError(CrudOperation.UPDATE, e));
	}

	private boolean validateCard(boolean accepting) {
		boolean previous = this.acceptingStartingWeightViolation;
		this.acceptingStartingWeightViolation = accepting;
		try {
			return this.binder.validate().isOk();
		} finally {
			this.acceptingStartingWeightViolation = previous;
		}
	}

	private Athlete getEditedAthlete() {
		return this.editedAthlete;
	}

	private TextField getErrors(BinderValidationStatus<?> validationStatus, StringBuilder sb) {
		TextField field = null;
		for (BindingValidationStatus<?> ve : validationStatus.getFieldValidationErrors()) {
			field = (TextField) ve.getField();
			ClassList fieldClasses = field.getElement().getClassList();
			fieldClasses.clear();
			fieldClasses.set("error", true);
			field.setReadOnly(false);
			field.setAutoselect(true);
			field.focus();
			if (sb.length() > 0) {
				sb.append("; ");
			}
			String message = ve.getMessage().orElse(Translator.translate("Error"));
			logger.debug("field message: {}", message);
			sb.append(message);
		}
		for (ValidationResult ve : validationStatus.getBeanValidationErrors()) {
			if (sb.length() > 0) {
				sb.append("; ");
			}
			String message = ve.getErrorMessage();
			logger.debug("bean message: {}", message);
			sb.append(message);
		}
		return field;
	}

	private void getFieldErrors(TextField change, BindingValidationStatus<?> status) {
		List<ValidationResult> r = status.getValidationResults();
		for (ValidationResult vr : r) {
			if (vr.isError()) {
				logger.debug("field {} : error {}", change.getId().get(), vr.getErrorMessage());
			} else {
				logger.trace("field {}: no error", change.getId().get());
			}
		}
	}

	private StringBuilder getInitialErrors(BinderValidationStatus<?> validationStatus) {
		StringBuilder sb = new StringBuilder();
		for (BindingValidationStatus<?> ve : validationStatus.getFieldValidationErrors()) {

			if (sb.length() > 0) {
				sb.append("; ");
			}
			String message = ve.getMessage().orElse(("Error"));
			sb.append(message);
		}
		for (ValidationResult ve : validationStatus.getBeanValidationErrors()) {
			if (sb.length() > 0) {
				sb.append("; ");
			}
			String message = ve.getErrorMessage();
			// logger.debug("bean message: {}",message);
			sb.append(message);
		}
		logger.debug("getInitialErrors from {} '{}'", LoggerUtils.whereFrom(), sb);
		return sb;
	}

	private Object getOrigin() {
		return this.origin;
	}

	private boolean isIgnoreErrors() {
		return BooleanUtils.isTrue(this.ignoreErrorsCheckbox == null ? null : this.ignoreErrorsCheckbox.getValue());
	}

	private Boolean isLiftResultChanged() {
		return this.liftResultChanged;
	}

	private boolean isUpdatingResults() {
		return this.updatingResults;
	}

	private void resetReadOnlyFields() {
		if (!this.editable) {
			this.binder.getFields().forEach(field -> field.setReadOnly(true));
			return;
		}
		// setErrorLabel undoes the readOnly status of fields
		this.snatch2AutomaticProgression.setReadOnly(true);
		this.snatch3AutomaticProgression.setReadOnly(true);
		this.cj2AutomaticProgression.setReadOnly(true);
		this.cj3AutomaticProgression.setReadOnly(true);

		this.snatch1Declaration.setReadOnly(false);
		this.snatch1Change1.setReadOnly(false);
		this.snatch1Change2.setReadOnly(false);

		this.snatch2Declaration.setReadOnly(false);
		this.snatch2Change1.setReadOnly(false);
		this.snatch2Change2.setReadOnly(false);

		this.snatch3Declaration.setReadOnly(false);
		this.snatch3Change1.setReadOnly(false);
		this.snatch3Change2.setReadOnly(false);

		this.cj1Declaration.setReadOnly(false);
		this.cj1Change1.setReadOnly(false);
		this.cj1Change2.setReadOnly(false);

		this.cj2Declaration.setReadOnly(false);
		this.cj2Change1.setReadOnly(false);
		this.cj2Change2.setReadOnly(false);

		this.cj3Declaration.setReadOnly(false);
		this.cj3Change1.setReadOnly(false);
		this.cj3Change2.setReadOnly(false);

		this.snatch1ActualLift.setReadOnly(!isUpdatingResults());
		this.snatch2ActualLift.setReadOnly(!isUpdatingResults());
		this.snatch3ActualLift.setReadOnly(!isUpdatingResults());
		this.cj1ActualLift.setReadOnly(!isUpdatingResults());
		this.cj2ActualLift.setReadOnly(!isUpdatingResults());
		this.cj3ActualLift.setReadOnly(!isUpdatingResults());
	}

	private void setActualLiftClass(BindingValidationStatus<?> status) throws NumberFormatException {
		TextField field = (TextField) status.getField();
		if (status.isError()) {
			field.getElement().getClassList().set("error", true);
			field.getElement().getClassList().set("good", false);
			field.getElement().getClassList().set("bad", false);
			field.focus();
			field.setAutofocus(true);
		} else {
			field.setInvalid(false);
			setLiftResultClass(field);
		}
	}

	/**
	 * set the automatic progressions. This is invoked as a validator because we don't want to be called if the entered value is invalid. Only the side-effects
	 * are interesting, so we return true.
	 *
	 * @param athlete
	 * @return true always
	 */
	private boolean setAutomaticProgressions(Athlete athlete) {
		String autoVal = athlete.getSnatch2AutomaticProgression(); // computeAutomaticProgression(value);
		this.snatch2AutomaticProgression.setValue(autoVal);
		autoVal = athlete.getSnatch3AutomaticProgression();
		this.snatch3AutomaticProgression.setValue(autoVal);

		autoVal = athlete.getCleanJerk2AutomaticProgression();
		this.cj2AutomaticProgression.setValue(autoVal);
		autoVal = athlete.getCleanJerk3AutomaticProgression();
		this.cj3AutomaticProgression.setValue(autoVal);

		return true;
	}

	private void setEditedAthlete(Athlete editedAthlete) {
		this.editedAthlete = editedAthlete;
	}

	private void setFocus(Athlete a) {
		setFocus(a, false);
	}

	private void setFocus(Athlete a, boolean hasErrors) {
		int targetRow = -1;
		int targetCol = -1;

		// reset current marker -- can be anywhere
		for (int col = CJ3; col >= SNATCH1; col--) {
			for (int row = ACTUAL; row > AUTOMATIC; row--) {
				this.textfields[row - 1][col - 1].removeClassName("current");
			}
		}

		// Check if any field has the "error" class - if so, don't show the yellow "current" marker
		// The pink error highlighting is sufficient
		boolean anyFieldHasError = false;
		TextField firstErrorField = null;
		for (int col = SNATCH1; col <= CJ3; col++) {
			for (int row = DECLARATION; row <= ACTUAL; row++) {
				TextField tf = this.textfields[row - 1][col - 1];
				if (tf != null && tf.getElement().getClassList().contains("error")) {
					anyFieldHasError = true;
					if (firstErrorField == null) {
						firstErrorField = tf;
					}
					break;
				}
			}
			if (anyFieldHasError && firstErrorField != null) {
				break;
			}
		}

		boolean startingWeightDeclarationViolation = this.cj1Declaration.getClassNames()
		        .contains("startingTotalDebtField");

		if ((hasErrors && !startingWeightDeclarationViolation) || anyFieldHasError) {
			if (firstErrorField != null) {
				firstErrorField.setAutofocus(true);
				firstErrorField.setAutoselect(true);
				firstErrorField.focus();
			}
			return;
		}

		// Compute the expected column based on athlete data (attempts done)
		// This is more reliable than checking TextField values which may not be populated yet
		int attemptsDone = a.getAttemptsDone();
		
		if (attemptsDone >= 6) {
			// All lifts done, no cell to highlight
			return;
		}
		
		// Determine which column corresponds to the next lift
		// attemptsDone: 0=Sn1, 1=Sn2, 2=Sn3, 3=CJ1, 4=CJ2, 5=CJ3
		int expectedCol;
		if (attemptsDone < 3) {
			expectedCol = SNATCH1 + attemptsDone; // SNATCH1, SNATCH2, or SNATCH3
		} else {
			expectedCol = CJ1 + (attemptsDone - 3); // CJ1, CJ2, or CJ3
		}

		// When not updating results (e.g., marshal screen), skip the ACTUAL row
		// since those cells are readonly and should not receive focus
		// Rows top-to-bottom: AUTOMATIC(2), DECLARATION(3), CHANGE1(4), CHANGE2(5), ACTUAL(6)
		int bottomRow = isUpdatingResults() ? ACTUAL : CHANGE2;

		// Normal case: find the topmost empty cell in a contiguous block from bottom up
		for (int row = bottomRow; row > AUTOMATIC; row--) {
			int tfRowIndex = row - 1;
			int tfColIndex = expectedCol - 1;
			TextField tf = this.textfields[tfRowIndex][tfColIndex];
			String value = tf != null ? tf.getValue() : null;
			boolean empty = value == null || value.isBlank();
			if (empty) {
				targetRow = tfRowIndex;
				targetCol = tfColIndex;
			} else {
				break; // Hit a non-empty cell, stop - targetRow/targetCol has the topmost empty
			}
		}

		if (targetCol >= 0 && targetRow >= 0) {
			// a suitable cell was found, set focus
			this.textfields[targetRow][targetCol].setAutofocus(true);
			this.textfields[targetRow][targetCol].setAutoselect(true);
			this.textfields[targetRow][targetCol].focus();
			this.textfields[targetRow][targetCol].addClassName("current");
		}
	}

	private void setLiftResultChanged(Boolean liftResultChanged) {
		// logger.debug("liftResultChanged {}", liftResultChanged);
		this.liftResultChanged = liftResultChanged;
	}

	private void setLiftResultClass(TextField field) {
		String value = field.getValue();
		boolean empty = value == null || value.trim().isEmpty();
		if (empty) {
			field.getElement().getClassList().clear();
			if (!isUpdatingResults()) {
				field.getElement().getClassList().add("readonly");
				field.setReadOnly(true);
			} else {
				field.setReadOnly(false);
			}
		} else if (value != null && value.equals("-")) {
			field.getElement().getClassList().clear();
			field.getElement().getClassList().add("bad");
			if (!isUpdatingResults()) {
				field.getElement().getClassList().add("readonly");
				field.setReadOnly(true);
			} else {
				field.setReadOnly(false);
			}
		} else {
			int intValue = Integer.parseInt(value);
			field.getElement().getClassList().clear();
			field.getElement().getClassList().add((intValue <= 0 ? "bad" : "good"));
			if (!isUpdatingResults()) {
				field.getElement().getClassList().add("readonly");
				field.setReadOnly(true);
			} else {
				field.setReadOnly(false);
			}
		}
	}

	private void setUpdatingResults(Boolean b) {
		this.updatingResults = b;
	}

	private GridLayout setupGrid() {
		GridLayout gridLayout = new GridLayout();
		gridLayout.setTemplateRows(new Repeat(ACTUAL, new Flex(1)));
		gridLayout.setTemplateColumns(new Repeat(CJ3, new Flex(1)));
		gridLayout.setGap(new Length("0.8ex"), new Length("1.2ex"));

		// column headers
		atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("Snatch1")), HEADER, SNATCH1, RowAlign.CENTER,
		        ColumnAlign.CENTER);
		atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("Snatch2")), HEADER, SNATCH2, RowAlign.CENTER,
		        ColumnAlign.CENTER);
		atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("Snatch3")), HEADER, SNATCH3, RowAlign.CENTER,
		        ColumnAlign.CENTER);
		atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("C_and_J_1")), HEADER, CJ1, RowAlign.CENTER,
		        ColumnAlign.CENTER);
		atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("C_and_J_2")), HEADER, CJ2, RowAlign.CENTER,
		        ColumnAlign.CENTER);
		atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("C_and_J_3")), HEADER, CJ3, RowAlign.CENTER,
		        ColumnAlign.CENTER);

		// row headings
		atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("AutomaticProgression")), AUTOMATIC, LEFT,
		        RowAlign.CENTER, ColumnAlign.END);
		atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("Declaration")), DECLARATION, LEFT,
		        RowAlign.CENTER, ColumnAlign.END);
		atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("Change_1")), CHANGE1, LEFT, RowAlign.CENTER,
		        ColumnAlign.END);
		atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("Change_2")), CHANGE2, LEFT, RowAlign.CENTER,
		        ColumnAlign.END);
		atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("WeightLifted")), ACTUAL, LEFT, RowAlign.CENTER,
		        ColumnAlign.END);
		if (Competition.getCurrent().isCustomScore()) {
			atRowAndColumn(gridLayout, new NativeLabel(Translator.translate("Score")), CUSTOM, LEFT, RowAlign.CENTER,
			        ColumnAlign.END);
		}

		return gridLayout;
	}
}
