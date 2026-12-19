/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.shared;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.slf4j.LoggerFactory;

import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Hr;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.radiobutton.RadioGroupVariant;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.data.renderer.TextRenderer;
import com.vaadin.flow.function.SerializableSupplier;
import com.vaadin.flow.router.QueryParameters;

import app.owlcms.access.AccessUi;
import app.owlcms.access.Principal;
import app.owlcms.audit.AuditActor;
import app.owlcms.apputils.queryparameters.BaseContent;
import app.owlcms.components.fields.DurationField;
import app.owlcms.data.group.Group;
import app.owlcms.fieldofplay.BreakController;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.IBreakTimer;
import app.owlcms.i18n.Translator;
import app.owlcms.nui.lifting.AnnouncerContent;
import app.owlcms.nui.lifting.MedalCeremonyContent;
import app.owlcms.nui.lifting.UIEventProcessor;
import app.owlcms.nui.shared.SessionSelectionGuard.ActionKind;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.CeremonyType;
import app.owlcms.uievents.UIEvent;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.URLUtils;
import ch.qos.logback.classic.Logger;

@SuppressWarnings("serial")
public class BreakManagement extends BaseContent implements BreakController {

	public class LazyComponent extends Div {
		public LazyComponent(
		        SerializableSupplier<? extends Component> supplier) {
			addAttachListener(e -> {
				if (getElement().getChildCount() == 0) {
					add(supplier.get());
				}
			});
		}
	}

	private static final Duration DEFAULT_DURATION = Duration.ofMinutes(10L);
	private static final Duration LATE_INTRODUCTION_THRESHOLD = Duration.ofMinutes(5L);
	final private Logger logger = (Logger) LoggerFactory.getLogger(BreakManagement.class);
	private Button endIntroButton;
	private Button endOfficials;
	private Button endInterruption = null;
	private Button startIntroButton;
	private Button startOfficials;
	private Button stopCompetition = null;
	private Button endCountdown = null;
	private Button startCountdown = null;
	private BreakType breakType;
	private RadioButtonGroup<BreakType> countdownRadios;
	private List<BreakType> countdowns;
	private CountdownType countdownType;
	private RadioButtonGroup<CountdownType> countdownTypeRadios;
	private DatePicker datePicker = new DatePicker();
	private DurationField durationField = new DurationField();
	private FieldOfPlay fop;
	private RadioButtonGroup<BreakType> interruptionRadios;
	private List<BreakType> interruptions;
	private NativeLabel minutes;
	private Paragraph noCountdown = new Paragraph();
	private Object origin;
	private Dialog parentDialog;
	private TimePicker timePicker = new TimePicker();
	private Long timeRemaining = null;
	private EventBus uiEventBus;
	private Paragraph waitText = new Paragraph(Translator.translate("Wait.Text"));
	// private Paragraph countdownActiveError = new Paragraph(
	// Translator.translate("BreakManagement.countdownActiveError"));
	// private Paragraph interruptionActiveError = new Paragraph(
	// Translator.translate("BreakManagement.interruptionActiveError"));
	private Paragraph countdownSelectionRequired = new Paragraph(
	        Translator.translate("BreakManagement.needCountdownSelection"));
	private Paragraph interruptionSelectionRequired = new Paragraph(
	        Translator.translate("BreakManagement.needInterruptionSelection"));
	private VerticalLayout countdownTypeLayout;
	private BreakType requestedBreak;
	private CountdownType requestedCountdownType;
	private boolean lazyCreated;

	/**
	 * Set the break according to the requester (announcer/marshall typically)
	 *
	 * @param fop
	 * @param requestedBreak
	 * @param requestedCountdownType
	 * @param countdownSecondsRemaining
	 * @param parentDialog
	 * @param origin
	 */
	BreakManagement(Principal principal, FieldOfPlay fop, BreakType requestedBreak,
	        CountdownType requestedCountdownType, Integer countdownSecondsRemaining, Dialog parentDialog, Object origin) {
		super(principal);
		FieldOfPlay effectiveFop = Objects.requireNonNull(fop, "FieldOfPlay required");
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}BreakManagement request {} {} {} {}",
			        FieldOfPlay.getLoggingName(effectiveFop), requestedBreak, requestedCountdownType,
			        effectiveFop.getState(),
			        effectiveFop.getBreakType());
		}
		setPadding(false);
		setMargin(false);
		this.setSizeFull();
		this.fop = effectiveFop;
		setFop(this.fop);
		if (effectiveFop.getState() == FOPState.INACTIVE || effectiveFop.getBreakType() == BreakType.GROUP_DONE) {
			this.requestedBreak = BreakType.BEFORE_INTRODUCTION;
			this.requestedCountdownType = CountdownType.TARGET;
		} else if (effectiveFop.getState() == FOPState.BREAK) {
			this.requestedBreak = null;
			this.requestedCountdownType = null;
			initFromFOP(parentDialog, origin);
			return;
		} else if (requestedBreak == null && effectiveFop.getState() != FOPState.BREAK) {
			this.requestedBreak = BreakType.TECHNICAL;
			this.requestedCountdownType = CountdownType.INDEFINITE;
		} else {
			this.requestedBreak = requestedBreak;
			this.requestedCountdownType = requestedCountdownType;
		}
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}request {}", logPrefix(), this.requestedBreak);
		}
		this.setBreakType(this.requestedBreak);
		this.setCountdownType(this.requestedCountdownType);

		initState(origin, this.requestedBreak, this.requestedCountdownType);
		createUI(parentDialog);
		setEnablement();
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}request done {}", logPrefix(), this.requestedBreak);
		}
	}

	/**
	 * Set the break according to field of play.
	 *
	 * @param origin the origin
	 */
	BreakManagement(Principal principal, FieldOfPlay fop, Dialog parentDialog, Object origin) {
		super(principal);
		this.requestedBreak = null;
		this.requestedCountdownType = null;
		this.fop = Objects.requireNonNull(fop, "FieldOfPlay required");
		setFop(this.fop);
		initFromFOP(parentDialog, origin);
	}
    
	private String logPrefix() {
		return FieldOfPlay.getLoggingName(this.fop);
	}

	/**
	 * Everything has been created and has meaningful values, add value change listeners now to avoid spuriuous triggering during interface build-up.
	 *
	 * @see com.vaadin.flow.component.Component#onAttach(com.vaadin.flow.component.AttachEvent)
	 */
	@Override
	protected void onAttach(AttachEvent attachEvent) {
		super.onAttach(attachEvent);
		FieldOfPlay currentFop = this.fop;
		if (currentFop != null) {
			// transient dialog content: tie the subscription to this component, not to the UI
			this.uiEventBus = currentFop.getUiEventBus();
			SafeEventBusRegistration.registerSubscriber(this, this.uiEventBus);
		}

		addListeners();
	}

	@Override
	protected void onDetach(DetachEvent detachEvent) {
		SafeEventBusRegistration.unregisterSubscriber(this, this.uiEventBus);
		super.onDetach(detachEvent);
	}

	private void addListeners() {
		this.countdownTypeRadios.addValueChangeListener(e -> {
			if (!e.isFromClient()) {
				return;
			}
			CountdownType cType = e.getValue();
			setCountdownFieldVisibility(cType);
			this.startCountdown.setEnabled(true);
		});
		this.interruptionRadios.addValueChangeListener(event -> {
			if (!event.isFromClient()) {
				return;
			}
			setBreakValue(event.getValue());
			setBreakType(event.getValue());
		});
		this.countdownRadios.addValueChangeListener(event -> {
			if (!event.isFromClient()) {
				return;
			}
			// logger.debug("bt new value {} {}", event.getValue(), LoggerUtils.whereFrom());

			BreakType bType = event.getValue();
			if (bType == BreakType.BEFORE_INTRODUCTION || bType == BreakType.CEREMONY) {
				computeDefaultTimeValues();
			}
			CountdownType mapBreakTypeToCountdownType = mapBreakTypeToDurationValue(bType);
			setCountdownTypeValue(mapBreakTypeToCountdownType);
			setBreakValue(bType);
			if (bType == BreakType.FIRST_CJ) {
				fixCJBreakDuration();
			} else {
				setDurationField(DEFAULT_DURATION);
			}
			setBreakType(bType);
			applyLateIntroduction();
			this.startCountdown.setEnabled(true);
		});
		this.durationField.addValueChangeListener(e -> {
			if (!e.isFromClient()) {
			}
			// computeTimerRemainingFromFields(CountdownType.DURATION);
			// doResetTimer(this.timeRemaining.intValue());
		});
		this.timePicker.addValueChangeListener(e -> {
			if (!e.isFromClient()) {
			}
			// computeTimerRemainingFromFields(CountdownType.TARGET);
			// doResetTimer(this.timeRemaining.intValue());
		});
		this.datePicker.addValueChangeListener(e -> {
			if (!e.isFromClient()) {
			}
			// computeTimerRemainingFromFields(CountdownType.TARGET);
			// doResetTimer(this.timeRemaining.intValue());
		});
	}

	/**
	 * Countdown to use when there is little time left before the scheduled introduction.
	 *
	 * @param scheduled scheduled time of the session, may be null
	 * @param now       current time
	 * @return null if there is no schedule or at least 5 minutes remain, zero if late, otherwise the time remaining rounded up to
	 *         the next minute
	 */
	static Duration lateIntroductionDuration(LocalDateTime scheduled, LocalDateTime now) {
		if (scheduled == null) {
			return null;
		}
		Duration remaining = Duration.between(now, scheduled);
		if (remaining.compareTo(LATE_INTRODUCTION_THRESHOLD) >= 0) {
			return null;
		}
		if (remaining.isNegative()) {
			return Duration.ZERO;
		}
		Duration wholeMinutes = remaining.truncatedTo(ChronoUnit.MINUTES);
		return wholeMinutes.equals(remaining) ? wholeMinutes : wholeMinutes.plusMinutes(1);
	}

	/**
	 * When a session that has not started is about to be introduced late, propose a duration instead of a target time.
	 */
	private void applyLateIntroduction() {
		Group group = this.fop.getGroup();
		// a session that is done keeps its past scheduled time until the next one is selected
		if (getBreakType() != BreakType.BEFORE_INTRODUCTION || this.fop.getState() != FOPState.INACTIVE
		        || group == null || group.isDone()) {
			return;
		}
		Duration duration = lateIntroductionDuration(group.getCompetitionTime(), LocalDateTime.now());
		if (duration != null) {
			setCountdownTypeValue(CountdownType.DURATION);
			setDurationField(duration);
		}
	}

	public void fixCJBreakDuration() {
		if (countdownRadios.getValue() == BreakType.FIRST_CJ && this.fop != null) {
			Group group2 = this.fop.getGroup();
			if (group2 != null) {
				int computedCJBreakDuration = group2.getCleanJerkBreakMinutes();
				setDurationField(Duration.ofMinutes(computedCJBreakDuration));
			} else {
			}
		}
	}

	private void assembleDialog(VerticalLayout dialogLayout) {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}assembleDialog {} {}", logPrefix(), this.requestedBreak,
			        LoggerUtils.whereFrom());
			// createTimerDisplay();
			// dialogLayout.add(timer);
		}

		VerticalLayout ci = createInterruptionColumn();
		VerticalLayout cb = createCountdownColumn();

		TabSheet ts = new TabSheet();
		Tab iTab = ts.add(Translator.translate("BreakManagement.InterruptionsAndJury"), ci);
		Tab bTab = ts.add(Translator.translate("BreakManagement.BreaksAndCeremonies"),
		        new LazyComponent(
		                () -> {
			                VerticalLayout cc = createCeremoniesColumn();
			                HorizontalLayout bc = new HorizontalLayout(cb, cc);
			                bc.setSizeFull();
			                bc.setJustifyContentMode(JustifyContentMode.EVENLY);
			                if (!this.lazyCreated) {
				                selected();
				                this.lazyCreated = true;
			                }
			                return bc;
		                }));

		ts.addSelectedChangeListener((e) -> {
			// don't run until after the lazy tab has been created.
			if (this.lazyCreated) {
				selected();
			}
		});
		this.setSizeFull();
		ts.setSizeFull();

		if (this.requestedBreak != null
		        || this.fop.getState() == FOPState.INACTIVE
		        || (this.fop.getState() == FOPState.BREAK
		                && (this.fop.getBreakType().isCountdown()
		                        || this.fop.getBreakType() == BreakType.GROUP_DONE))) {
			if (this.logger.isDebugEnabled()) {
				this.logger.debug("{}selecting tab", logPrefix());
			}
			ts.setSelectedTab(getBreakType().isInterruption() ? iTab : bTab);
		}

		dialogLayout.add(ts);
	}

	private void computeDefaultTimeValues() {
		logger.debug("{}setting default duration as default {} {}", logPrefix(), LoggerUtils.whereFrom(),
		        this.fop.getBreakType());
		setDurationField(DEFAULT_DURATION);

		if (this.fop.getGroup() != null
		        && this.fop.getGroup().getCompetitionTime() != null
		        && this.fop.getGroup().getCompetitionTime().isAfter(LocalDateTime.now())) {
			this.datePicker.setValue(this.fop.getGroup().getCompetitionTime().toLocalDate());
			this.timePicker.setValue(this.fop.getGroup().getCompetitionTime().toLocalTime());
			return;
		}

		int timeStep = 30;
		this.timePicker.setStep(Duration.ofMinutes(timeStep));
		LocalTime nowTime = LocalTime.now();
		int nowMin = nowTime.getMinute();
		int nowHr = nowTime.getHour();
		int previousStepMin = (nowMin / timeStep) * timeStep; // between 0 and 50
		int nextStepMin = (previousStepMin + timeStep) % 60;
		this.logger.trace("previousStepMin = {} nextStepMin = {}", previousStepMin, nextStepMin);
		int nextHr = (nextStepMin == 0 ? nowHr + 1 : nowHr);
		LocalDate nextDate = LocalDate.now();
		if (nextHr >= 24) {
			nextDate.plusDays(1);
			nextHr = nextHr % 24;
		}
		this.datePicker.setValue(nextDate);
		this.datePicker.setWidth("16ch");
		this.timePicker.setValue(LocalTime.of(nextHr, nextStepMin));
		this.timePicker.setWidth("11ch");
	}

	private Integer computeTimerRemainingFromFields(boolean interruption, CountdownType countdownType) {
		// logger.debug("computeTimerRemainingFromFields");
		Integer tr;
		if (interruption || countdownType == CountdownType.INDEFINITE) {
			tr = null;
		} else if (countdownType == CountdownType.TARGET) {
			// recompute duration, in case there was a pause.
			setBreakTimerFromFields(false);
			tr = this.timeRemaining != null ? this.timeRemaining.intValue() : null;
		} else {
			setBreakTimerFromFields(false);
			tr = this.timeRemaining != null ? this.timeRemaining.intValue() : null;
		}
		return tr;
	}

	private VerticalLayout createCeremoniesColumn() {
		VerticalLayout ce = new VerticalLayout();

		HorizontalLayout introButtons = new HorizontalLayout();
		this.startIntroButton = new Button(
		        Translator.translate("BreakMgmt.startIntro"), (e) -> {
			        FieldOfPlay currentFop = this.fop;
			        // do nothing if we are already during introduction
			        if (currentFop == null || currentFop.getCeremonyType() == CeremonyType.INTRODUCTION) {
				        return;
			        }

			        SessionSelectionGuard.ensureReadySession(currentFop, this.getOrigin(),
			                AuditActor.capture(getPrincipal(), this.getOrigin()), ActionKind.INTRODUCTION, () -> {
				        startBreakIfNeeded(currentFop);
				        this.startIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.endIntroButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.startOfficials.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.endOfficials.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);

				        masterStartCeremony(currentFop, CeremonyType.INTRODUCTION);
			        });

			        // close so we can read the list of participants
			        // parentDialog.close();
		        });
		this.startIntroButton.setTabIndex(-1);
		this.endIntroButton = new Button(
		        Translator.translate("BreakMgmt.endIntro"), (e) -> {
			        FieldOfPlay currentFop = this.fop;
			        if (currentFop == null) {
				        return;
			        }
			        if (currentFop.getCeremonyType() != CeremonyType.INTRODUCTION) {
				        this.startIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.endIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.startOfficials.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.endOfficials.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        return;
			        }
			        SessionSelectionGuard.ensureReadySession(currentFop, this.getOrigin(),
			                AuditActor.capture(getPrincipal(), this.getOrigin()), ActionKind.START, () -> {
				        this.startIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.endIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.startOfficials.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.endOfficials.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        masterEndCeremony(currentFop, CeremonyType.INTRODUCTION);

				        this.durationField.setValue(DEFAULT_DURATION);
				        this.countdownTypeRadios.setValue(CountdownType.DURATION);
				        this.countdownRadios.setValue(BreakType.FIRST_SNATCH);
				        setBreakType(BreakType.FIRST_SNATCH);
				        setCountdownType(CountdownType.DURATION);
				        this.timeRemaining = DEFAULT_DURATION.toMillis();
				        currentFop.startCountdown(BreakType.FIRST_SNATCH,
				                Math.toIntExact(this.timeRemaining), getOrigin());
				        this.startCountdown.setEnabled(false);
			        });
		        });
		this.endIntroButton.setTabIndex(-1);
		this.startIntroButton.addThemeNames("secondary", "contrast");
		this.endIntroButton.addThemeNames("secondary", "contrast");

		introButtons.add(this.startIntroButton, this.endIntroButton);

		ce.add(label("BreakMgmt.IntroductionOfAthletes"));
		ce.add(introButtons);

		HorizontalLayout officialsButtons = new HorizontalLayout();
		this.startOfficials = new Button(
		        Translator.translate("BreakMgmt.startOfficials"), (e) -> {
		        	FieldOfPlay currentFop = this.fop;
		        	if (currentFop == null) {
		        		return;
		        	}
		        	// do nothing if we are already during officials introduction
		        	if (currentFop.getCeremonyType() == CeremonyType.OFFICIALS_INTRODUCTION) {
		        		return;
		        	}

			        SessionSelectionGuard.ensureReadySession(currentFop, this.getOrigin(),
			                AuditActor.capture(getPrincipal(), this.getOrigin()), ActionKind.INTRODUCTION, () -> {
				        startBreakIfNeeded(currentFop);
				        this.startIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.endIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.startOfficials.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				        this.endOfficials.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

				        masterStartCeremony(currentFop, CeremonyType.OFFICIALS_INTRODUCTION);
				        this.startCountdown.setEnabled(true);
			        });
		        });
		this.endOfficials = new Button(
		        Translator.translate("BreakMgmt.endOfficials"), (e) -> {
		        	FieldOfPlay currentFop = this.fop;
		        	if (currentFop == null) {
		        		return;
		        	}
		        	this.startOfficials.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		        	this.endOfficials.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
		        	if (currentFop.getCeremonyType() != CeremonyType.OFFICIALS_INTRODUCTION) {
		        		return;
		        	}
		        	masterEndCeremony(currentFop, CeremonyType.OFFICIALS_INTRODUCTION);
		        });
		this.endOfficials.setTabIndex(-1);
		this.startOfficials.addThemeNames("secondary", "contrast");
		this.endOfficials.addThemeNames("secondary", "contrast");
		officialsButtons.add(this.startOfficials, this.endOfficials);

		ce.add(new Hr());
		ce.add(label("BreakMgmt.IntroductionOfOfficials"));
		ce.add(officialsButtons);

		if (AccessUi.canOpen(getPrincipal(), MedalCeremonyContent.class, this.fop)) {
			ce.add(new Hr());
			Button medalCeremony = new Button(Translator.translate("PublicMsg.Medals"), new Icon(VaadinIcon.TROPHY));
			QueryParameters parameters = QueryParameters.simple(Map.of("fop", this.fop.getName()));
			medalCeremony.getElement().setAttribute("onClick",
			        "window.open('" + URLUtils.getUrlFromTargetClass(MedalCeremonyContent.class, null, parameters)
			                + "','MedalCeremonyContent_" + this.fop.getName() + "')");
			ce.add(medalCeremony);
		}

		return ce;
	}

	private Component createCountdownButtons() {
		this.startCountdown = new Button(Translator.translate("StartCountdown"), new Icon(VaadinIcon.TIMER), (e) -> {
			if (!e.isFromClient()) {
				return;
			}
			FieldOfPlay currentFop = this.fop;
			if (currentFop == null) {
				return;
			}
			BreakType value = this.countdownRadios.getValue();
			Runnable startAction = () -> {
				if (value != null && value != BreakType.SESSION &&
				        (value.isCountdown()
				                || (this.countdownTypeRadios.getValue() != CountdownType.INDEFINITE))) {
					// force FOP to accept our break and value as new
					currentFop.setBreakType(null);
					currentFop.setCountdownType(null);
					Integer tr = this.computeTimerRemainingFromFields(false, this.countdownTypeRadios.getValue());
					if (tr == null) {
						currentFop.getBreakTimer().setTimeRemaining(0, true);
					} else {
						currentFop.getBreakTimer().setTimeRemaining(tr, false);
					}
				}
				masterStartBreak(false);
			};
			ActionKind actionKind = actionKindForCountdown(value);
			if (actionKind != null) {
				SessionSelectionGuard.ensureReadySession(currentFop, this.getOrigin(),
				        AuditActor.capture(getPrincipal(), this.getOrigin()), actionKind, startAction);
			} else {
				startAction.run();
			}
		});
		this.startCountdown.getElement().setAttribute("theme", "primary contrast");
		this.startCountdown.getElement().setAttribute("title", Translator.translate("StartCountdown"));
		if (this.countdownRadios.getValue() != null) {
			enableStartCountdown(false);
		}

		this.endCountdown = new Button(Translator.translate("EndBreak"), new Icon(VaadinIcon.MICROPHONE),
		        endBreak(this.parentDialog, true));
		this.endCountdown.getElement().setAttribute("theme", "primary success");
		this.endCountdown.getElement().setAttribute("title", Translator.translate("EndBreak"));

		HorizontalLayout buttons = new HorizontalLayout();
		buttons.add(this.startCountdown, this.endCountdown);
		buttons.setSpacing(true);
		buttons.setMargin(false);
		buttons.setPadding(false);
		buttons.setJustifyContentMode(JustifyContentMode.AROUND);
		return buttons;
	}

	@SuppressWarnings("deprecation")
	private VerticalLayout createCountdownColumn() {
		this.countdownRadios = new RadioButtonGroup<>();
		this.countdownRadios.addThemeVariants(RadioGroupVariant.LUMO_VERTICAL);

	this.countdowns = Arrays.asList(BreakType.values()).stream()
		.filter(bt -> bt.isCountdown() && bt != BreakType.GROUP_DONE && bt != BreakType.SESSION)
		.collect(Collectors.toList());

		this.countdownRadios.setItems(this.countdowns);
		this.countdownRadios.setRenderer(new TextRenderer<>(
		        (item) -> {
			        String s = Translator.translate(BreakType.class.getSimpleName() + ".Label_" + item.name());
			        return s;
		        }));

		this.countdownTypeLayout = new VerticalLayout();
		this.countdownTypeRadios = new RadioButtonGroup<>();
		CountdownType[] values = CountdownType.values();
		List<CountdownType> list = Arrays.asList(values).stream()
		        .filter(t -> t != CountdownType.INDEFINITE)
		        .collect(Collectors.toList());
		this.countdownTypeRadios.setItems(list);
		this.countdownTypeRadios.setRenderer(new TextRenderer<>(
		        (item) -> Translator.translate(CountdownType.class.getSimpleName() + "." + item.name())));

		Locale locale = new Locale("en", "SE"); // ISO 8601 style dates and time
		this.timePicker.setLocale(locale);
		this.datePicker.setLocale(locale);
		this.minutes = new NativeLabel(Translator.translate("minutes"));

		Component countdownButtons = createCountdownButtons();

		VerticalLayout cd = new VerticalLayout();

		Div title2 = new Div(label("BreakType.Title"));
		title2.getElement().setAttribute("style", "margin-top: 1ex");
		this.noCountdown.getElement().setProperty("innerHTML", "&nbsp;");

		cd.add(title2);
		// cd.add(this.interruptionActiveError);
		cd.add(this.countdownSelectionRequired);
		cd.add(this.countdownRadios);

		this.countdownTypeLayout.add(this.countdownTypeRadios);
		this.countdownTypeLayout.add(this.noCountdown);
		this.countdownTypeLayout.add(this.waitText);
		this.countdownTypeLayout.add(this.durationField);
		this.countdownTypeLayout.add(new HorizontalLayout(this.datePicker, this.timePicker));
		this.countdownTypeLayout.setMargin(false);
		this.countdownTypeLayout.setSpacing(false);
		this.countdownTypeLayout.setPadding(false);

		cd.add(new Hr(), this.countdownTypeLayout, countdownButtons);
		cd.setSpacing(false);
		cd.setMargin(false);

		return cd;
	}

	private Component createInterruptionButtons(RadioButtonGroup<BreakType> interruptionRadios2) {
		this.stopCompetition = new Button(Translator.translate("StopCompetition"), new Icon(VaadinIcon.EXCLAMATION),
		        (e) -> {
		        	FieldOfPlay currentFop = this.fop;
		        	if (!e.isFromClient() || currentFop == null) {
		        		return;
		        	}
		        	BreakType value = this.interruptionRadios.getValue();
		        	currentFop.setBreakType(value);
		        	currentFop.setCountdownType(null);
		        	currentFop.getBreakTimer().setTimeRemaining(0, true);
			        masterStartBreak(true);
			        if (getOrigin() != null && getOrigin().getClass().equals(AnnouncerContent.class)) {
			        	this.parentDialog.close();
			        }
		        });
		this.stopCompetition.getElement().setAttribute("theme", "primary error");
		this.stopCompetition.getElement().setAttribute("title", Translator.translate("StopCompetition"));
		if (interruptionRadios2.getValue() != null) {
			this.stopCompetition.setEnabled(true);
		}

		// breakPause = new Button(new Icon(VaadinIcon.PAUSE), (e) -> masterPauseBreak(null));
		// breakPause.getElement().setAttribute("theme", "primary contrast");
		// breakPause.getElement().setAttribute("title", Translator.translate("PauseCountdown"));

		this.endInterruption = new Button(Translator.translate("ResumeCompetition"), new Icon(VaadinIcon.MICROPHONE),
		        endBreak(this.parentDialog));
		this.endInterruption.getElement().setAttribute("theme", "primary success");
		this.endInterruption.getElement().setAttribute("title", Translator.translate("ResumeCompetition"));

		HorizontalLayout buttons = new HorizontalLayout();
		buttons.add(this.stopCompetition, this.endInterruption);
		buttons.setSpacing(true);
		buttons.setMargin(false);
		buttons.setPadding(false);
		buttons.setJustifyContentMode(JustifyContentMode.AROUND);
		return buttons;
	}

	private VerticalLayout createInterruptionColumn() {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}createInterruptionColumn {}", logPrefix(), LoggerUtils.whereFrom());
		}
		this.interruptionRadios = new RadioButtonGroup<>();
		this.interruptionRadios.addThemeVariants(RadioGroupVariant.LUMO_VERTICAL);
	this.interruptions = Arrays.asList(BreakType.values()).stream()
		.filter(countdownRadios -> countdownRadios.isInterruption() && countdownRadios != BreakType.SESSION)
		.collect(Collectors.toList());

		this.interruptionRadios.setRenderer(new TextRenderer<>(
		        (item) -> {
			        String s = Translator.translate(BreakType.class.getSimpleName() + "." + item.name());
			        return s;
		        }));
		this.interruptionRadios.addValueChangeListener(e -> {
			if (!e.isFromClient()) {
				return;
			}
			if (this.logger.isDebugEnabled()) {
				this.logger.debug("{}setting interruption radios to {} from {}", logPrefix(), e.getValue(),
				        LoggerUtils.whereFrom());
			}
			setEnablement();
			this.stopCompetition.setEnabled(true);
		});
		Component interruptionButtons = createInterruptionButtons(this.interruptionRadios);
		VerticalLayout cd = new VerticalLayout();
		this.interruptionRadios.setItems(this.interruptions);

		BreakType bt = getBreakType();
		setInterruptionRadios(this.interruptions.contains(bt) ? bt : BreakType.TECHNICAL);
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}interruptionRadios {} value={}", logPrefix(), this.interruptions,
			        this.interruptionRadios.getValue());
		}

		Div title1 = new Div(label("InterruptionType.Title"));
		cd.add(title1);
		// cd.add(this.countdownActiveError);
		cd.add(this.interruptionSelectionRequired);
		cd.add(this.interruptionRadios);
		cd.add(interruptionButtons);

		return cd;
	}

	private void createUI(Dialog parentDialog) {
		this.parentDialog = parentDialog;
		assembleDialog(this);
	}

	private void enableStartCountdown(boolean b) {
		// logger.debug("enabled {} {}",b,LoggerUtils.whereFrom());
		this.startCountdown.setEnabled(b);
	}

	private ComponentEventListener<ClickEvent<Button>> endBreak(Dialog dialog) {
		return endBreak(dialog, false);
	}

	private ComponentEventListener<ClickEvent<Button>> endBreak(Dialog dialog, boolean vetCountdownSession) {
		return (e) -> {
			FieldOfPlay currentFop = this.fop;
			if (currentFop == null) {
				return;
			}
			Runnable finish = () -> {
				currentFop.fopEventPost(new FOPEvent.StartLifting(this.getOrigin()));
				enableStartCountdown(true);
				this.endCountdown.setEnabled(false);
				SafeEventBusRegistration.unregisterSubscriber(this, currentFop.getUiEventBus());
				dialog.close();
			};
			if (vetCountdownSession && shouldVetEndBreak(currentFop)) {
				SessionSelectionGuard.ensureReadySession(currentFop, this.getOrigin(),
				        AuditActor.capture(getPrincipal(), this.getOrigin()), ActionKind.START, finish);
			} else {
				finish.run();
			}
		};
	}

	private static ActionKind actionKindForCountdown(BreakType value) {
		if (value == BreakType.BEFORE_INTRODUCTION) {
			return ActionKind.INTRODUCTION;
		}
		if (value == BreakType.FIRST_SNATCH || value == BreakType.FIRST_CJ) {
			return ActionKind.START;
		}
		return null;
	}

	private static boolean shouldVetEndBreak(FieldOfPlay fop) {
		if (fop.getGroup() == null || fop.getState() == FOPState.INACTIVE) {
			return true;
		}
		BreakType currentBreak = fop.getBreakType();
		return currentBreak == BreakType.BEFORE_INTRODUCTION
		        || currentBreak == BreakType.FIRST_SNATCH
		        || currentBreak == BreakType.FIRST_CJ;
	}

	private BreakType getBreakType() {
		return this.breakType;
	}

	private CountdownType getCountdownType() {
		// logger.debug("get countdown type {} from {}", countdownType, LoggerUtils.whereFrom());
		return this.countdownType;
	}

	private Object getOrigin() {
		return this.origin;
	}

	private LocalDateTime getTarget() {
		if (getCountdownType() == CountdownType.INDEFINITE || getBreakType().isInterruption()) {
			return null;
		}
		final LocalDateTime target;
		LocalDate date = this.datePicker.getValue();
		LocalTime time = this.timePicker.getValue();
		if (date == null) {
			date = LocalDate.now();
		}
		if (time == null) {
			time = LocalTime.now();
		}
		target = LocalDateTime.of(date, time);
		return target;
	}

	private void inferCountdownFromStage() {
		switch (this.fop.getCurrentStage()) {
			case CLEANJERK -> {
				this.countdownRadios.setValue(BreakType.FIRST_CJ);
			}
			case SNATCH -> this.countdownRadios.setValue(BreakType.FIRST_SNATCH);
			default -> throw new IllegalArgumentException("Unexpected value: " + this.fop.getCurrentStage());
		}
		this.durationField.setValue(DEFAULT_DURATION);
		fixCJBreakDuration();
		this.setCountdownType(CountdownType.DURATION);
	}

	private void initFromFOP(Dialog parentDialog, Object origin) {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}BreakManagement FOP", logPrefix());
		}
		if (this.fop == null) {
			this.logger.error("BreakManagement initialised without FieldOfPlay");
			return;
		}

		CountdownType countdownType2 = this.fop.getCountdownType();
		BreakType breakType2 = this.fop.getBreakType();
		initState(origin,
		        breakType2 != null ? breakType2
		                : (this.requestedBreak != null ? this.requestedBreak : BreakType.TECHNICAL),
		        countdownType2 != null ? countdownType2 : mapBreakTypeToDurationValue(breakType2));
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}after initState", logPrefix());
		}
		createUI(parentDialog);
		setEnablement();
	}

	private void initState(Object origin, BreakType brt, CountdownType cdt) {
		this.setOrigin(origin);
		this.setBreakType(brt);
		this.setCountdownType(cdt);
	}

	private NativeLabel label(String key) {
		NativeLabel label = new NativeLabel(Translator.translate(key));
		label.getElement().setAttribute("style", "font-weight: bold");
		return label;
	}

	private CountdownType mapBreakTypeToDurationValue(BreakType bType) {
		CountdownType cType;
		if (bType == BreakType.FIRST_SNATCH || bType == BreakType.FIRST_CJ) {
			cType = CountdownType.DURATION;
		} else if (bType == BreakType.BEFORE_INTRODUCTION || bType == BreakType.GROUP_DONE) {
			cType = CountdownType.TARGET;
		} else {
			cType = CountdownType.INDEFINITE;
		}
		return cType;
	}

	private void masterEndCeremony(FieldOfPlay fop, CeremonyType ceremonyType) {
		fop.fopEventPost(new FOPEvent.CeremonyDone(ceremonyType, this.getOrigin()));
	}

	private void masterStartBreak(boolean interruption) {
		if (!interruption) {
			this.startIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
			this.endIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
			this.startOfficials.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
			this.endOfficials.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
		}

		FieldOfPlay currentFop = this.fop;
		if (currentFop != null) {
			masterStartBreak(currentFop, interruption);
		}
		// e.getSource().setEnabled(false);
		// logger.debug("start break disable start");
		setEnablement();
	}

	private void masterStartBreak(FieldOfPlay fop, boolean interruption) {
		if (this.timeRemaining == null && fop.getBreakTimer() != null) {
			this.timeRemaining = (long) fop.getBreakTimer().liveTimeRemaining();
		}
		if (interruption) {
			fop.fopEventPost(new FOPEvent.BreakStarted(
			        this.interruptionRadios.getValue(),
			        CountdownType.INDEFINITE,
			        null,
			        null,
			        true,
			        this.getOrigin()));
		} else {
			// this.setBreakTimerFromFields(false);
			fop.fopEventPost(new FOPEvent.BreakStarted(
			        getBreakType(),
			        getCountdownType(),
			        getCountdownType() == CountdownType.INDEFINITE
			                ? null
			                : this.timeRemaining.intValue(),
			        getTarget(),
			        getCountdownType() == CountdownType.INDEFINITE,
			        this.getOrigin()));
		}
	}

	private void masterStartCeremony(FieldOfPlay fop, CeremonyType ceremonyType) {
		fop.fopEventPost(
		        new FOPEvent.CeremonyStarted(ceremonyType, fop.getGroup(), null, this));
	}

	private void selected() {
		if (this.requestedBreak != null) {
			setBreakValue(this.requestedBreak);
			computeDefaultTimeValues();
			// if we entered as an interruption, the switch to a break would be for a duration
			// (e.g. broken platform, fixed, give athletes a warm-up duration before resuming).
			setCountdownTypeValue(
			        this.requestedBreak.isInterruption() ? CountdownType.DURATION : this.requestedCountdownType);
			applyLateIntroduction();
			setEnablement();
		} else {
			syncWithFop();
		}
	}

	private void setBreakTimerFromFields(boolean interruption) {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}setBreakTimerFromFields from={}", logPrefix(), LoggerUtils.whereFrom());
		}
		LocalDateTime now = LocalDateTime.now();

		CountdownType cType = this.countdownTypeRadios.getValue();
		BreakType bType;

		if (!interruption) {
			bType = this.countdownRadios.getValue();
			cType = this.countdownTypeRadios.getValue();
			this.setBreakType(bType);
			this.setCountdownType(cType);
		} else {
			bType = this.interruptionRadios.getValue();
			if (bType != null && bType.isInterruption()) {
				this.fop.getBreakTimer().setIndefinite();
			}
		}

		final CountdownType curCType = cType;
		this.logger.debug("{}--- interruption {} {} {}", logPrefix(), interruption, curCType, bType);
		FieldOfPlay currentFop = this.fop;
		if (currentFop == null) {
			return;
		}
		if (!interruption && curCType == CountdownType.TARGET) {
			LocalDateTime target = getTarget();
			this.timeRemaining = now.until(target, ChronoUnit.MILLIS);
			currentFop.getBreakTimer().setTimeRemaining(this.timeRemaining.intValue(), false);
			currentFop.getBreakTimer().setBreakDuration(this.timeRemaining.intValue());
			currentFop.getBreakTimer().setEnd(null);
		} else if (interruption || curCType == CountdownType.INDEFINITE) {
			currentFop.getBreakTimer().setIndefinite();
			this.timeRemaining = null;
		} else {
			Duration value;
			value = this.durationField.getValue();
			value = (value == null ? DEFAULT_DURATION : value);
			this.timeRemaining = (value != null ? value.toMillis() : 0L);
			currentFop.getBreakTimer().setTimeRemaining(this.timeRemaining.intValue(), false);
			currentFop.getBreakTimer().setBreakDuration(this.timeRemaining.intValue());
			currentFop.getBreakTimer().setEnd(null);
		}
	}

	private void setBreakType(BreakType breakType) {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}set break type {} from {}", logPrefix(), breakType, LoggerUtils.whereFrom());
		}
		this.breakType = breakType;
	}

	private void setBreakValue(BreakType breakType) {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}setBreakValue {} from {}", logPrefix(), breakType, LoggerUtils.whereFrom());
		}

		// figure out what the best countdown match would be
		if (this.fop.getState() == FOPState.INACTIVE) {
			if (this.countdownRadios.getValue() == null) {
				// default value
				this.countdownRadios.setValue(BreakType.BEFORE_INTRODUCTION);
			}
		} else if (this.fop.getState() != FOPState.BREAK) {
			// we are lifting.
			if (this.countdownRadios.getValue() == null) {
				// default value
				inferCountdownFromStage();
			}
		} else if (this.fop.getBreakType() != null) {
			// not lifting.
			if (this.countdownRadios.getValue() == null) {
				// default value
				switch (this.fop.getBreakType()) {
					case BEFORE_INTRODUCTION -> this.countdownRadios.setValue(BreakType.BEFORE_INTRODUCTION);
					case FIRST_CJ -> {
						this.countdownRadios.setValue(BreakType.FIRST_CJ);
						fixCJBreakDuration();
					}
					case FIRST_SNATCH -> this.countdownRadios.setValue(BreakType.FIRST_SNATCH);
					case GROUP_DONE -> this.countdownRadios.setValue(BreakType.BEFORE_INTRODUCTION);
					case SNATCH_DONE -> {
						this.countdownRadios.setValue(BreakType.FIRST_CJ);
						fixCJBreakDuration();
					}
					default -> inferCountdownFromStage();
				}
			}
		}

		this.logger.debug("{}countdownRadios inferred as {}", logPrefix(), this.countdownRadios.getValue());

		// this.countdownRadios.setValue(this.countdowns.contains(breakType) ? breakType : null);
		// setInterruptionRadios(this.interruptions.contains(breakType) ? breakType : null);

		// logger.debug("set countdown radio value {} from {}", countdownRadios.getValue(), LoggerUtils.whereFrom());
		// logger.debug("set interruption radio value {} from {}", interruptionRadios.getValue(),
		// LoggerUtils.whereFrom());
		boolean inactiveOrBreak = (this.fop.getState() == FOPState.BREAK) || this.fop.getState() == FOPState.INACTIVE;
		if (this.countdownRadios.getValue() == null) {
			setCountdownTypeValue(null);
			enableStartCountdown(false);
			this.endCountdown.setEnabled(false);
		} else {
			if (inactiveOrBreak) {
				enableStartCountdown(this.countdownRadios.getValue() != null);
				this.endCountdown.setEnabled(true);
			} else {
				if (this.logger.isDebugEnabled()) {
					this.logger.debug("{}disabling countdown start", logPrefix());
				}
				enableStartCountdown(true);
				this.endCountdown.setEnabled(true);
			}
		}

		if (this.interruptionRadios.getValue() == null) {
			this.stopCompetition.setEnabled(false);
			this.endInterruption.setEnabled(false);
		} else {
			// this.stopCompetition
			// .setEnabled(getBreakType().isInterruption() || this.fop.getBreakType() == BreakType.GROUP_DONE ? true :
			// false);
			this.stopCompetition.setEnabled(true);
			this.endInterruption.setEnabled(true);
		}

	}

	private void setCeremonyButtonHighlight(BreakType breakType2) {
		if (breakType2 == BreakType.FIRST_SNATCH) {
			if (this.fop.getCeremonyType() == CeremonyType.INTRODUCTION) {
				this.startIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				this.endIntroButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
				this.startOfficials.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				this.endOfficials.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
			} else if (this.fop.getCeremonyType() == CeremonyType.OFFICIALS_INTRODUCTION) {
				this.startIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				this.endIntroButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				this.startOfficials.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
				this.endOfficials.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
			}
		}
	}

	private void setCountdownFieldVisibility(CountdownType cType) {
		// logger.debug("setCountdownFieldVisibility {} from {}", cType, LoggerUtils.whereFrom());
		if (cType == CountdownType.DURATION) {
			switchToDuration();
		} else if (cType == CountdownType.TARGET) {
			switchToTarget();
		} else if (cType == CountdownType.INDEFINITE) {
			switchToIndefinite();
		} else {
			switchToNoCountdown();
		}
	}

	private void setCountdownType(CountdownType countdownType) {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}setCountdownType {} from {}", logPrefix(), countdownType,
			        LoggerUtils.whereFrom());
		}
		this.countdownType = countdownType;
	}

	private void setCountdownTypeValue(CountdownType ct2) {
		this.logger.debug("{}setting countdownTypeRadios {} from {}", logPrefix(), ct2, LoggerUtils.whereFrom());
		setCountdownType(ct2);
		this.countdownTypeRadios.setValue(ct2);
		setCountdownFieldVisibility(ct2);
		setCeremonyButtonHighlight(getBreakType());
	}

	private void setDurationField(Duration duration) {
		logger.debug("{}setDurationField {} {}", logPrefix(), duration, LoggerUtils.whereFrom());
		this.durationField.setValue(duration);
	}

	private void setDurationFields(int targetTimeDuration, Integer breakDuration) {
		// logger.debug("setDurationFieldsFromBreakTimer target={} duration={}", targetTimeDuration, breakDuration);
		setDurationField(breakDuration != null ? Duration.ofMillis(breakDuration) : DEFAULT_DURATION);
		LocalDateTime target = LocalDateTime.now().plus(targetTimeDuration, ChronoUnit.MILLIS);
		this.datePicker.setValue(target.toLocalDate());
		this.timePicker.setValue(target.toLocalTime());
		CountdownType value = this.countdownTypeRadios.getValue();
		if (value != null) {
			switch (value) {
				case DURATION:
					this.timeRemaining = (long) targetTimeDuration;
					break;
				case INDEFINITE:
					this.timeRemaining = null;
					break;
				case TARGET:
					this.timeRemaining = (long) targetTimeDuration;
					break;
			}
		}
	}

	private void setEnablement() {
		if (this.fop.getState() == FOPState.BREAK && this.fop.getBreakType() != BreakType.GROUP_DONE) {
			// this.countdownActiveError.getStyle().set("display",
			// this.fop.getBreakType().isCountdown() ? "block" : "none");
			// this.countdownActiveError.getStyle().set("background-color",
			// this.fop.getBreakType().isCountdown() ? "var(--lumo-error-color-10pct)" : "var(--lumo-base-color)");

			// this.interruptionActiveError.getStyle().set("display",
			// this.fop.getBreakType().isInterruption() ? "block" : "none");
			// this.interruptionActiveError.getStyle().set("background-color",
			// this.fop.getBreakType().isInterruption() ? "var(--lumo-error-color-10pct)"
			// : "var(--lumo-base-color)");
			// this.interruptionRadios.setEnabled(!this.fop.getBreakType().isCountdown());

			// this.countdownRadios.setEnabled(this.fop.getBreakType().isCountdown());
			// this.countdownTypeLayout.setEnabled(this.fop.getBreakType().isCountdown());
			this.waitText.getStyle().set("visibility", "hidden");

		} else {
			// logger.debug("setEnablement not break");
			// this.countdownActiveError.getStyle().set("display", "none");
			// this.interruptionActiveError.getStyle().set("display", "none");
			this.interruptionRadios.setEnabled(true);
			this.countdownRadios.setEnabled(true);
			this.countdownTypeLayout.setEnabled(true);
		}
		boolean requireCountdown = this.countdownRadios.getValue() == null && this.countdownRadios.isEnabled();
		this.countdownSelectionRequired.getStyle().set("display", requireCountdown ? "block" : "none");
		this.countdownSelectionRequired.getStyle().set("font-weight", requireCountdown ? "bold" : "normal");
		this.interruptionSelectionRequired.getStyle().set("display",
		        this.interruptionRadios.getValue() == null && this.interruptionRadios.isEnabled() ? "block" : "none");
	}

	private void setInterruptionRadios(BreakType breakType) {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}set interruption radios to {} from {}", logPrefix(), breakType,
			        LoggerUtils.whereFrom());
		}
		this.interruptionRadios.setValue(breakType);
	}

	private void setOrigin(Object origin) {
		this.origin = origin;
	}

	@Subscribe
	private void slaveBreakDone(UIEvent.BreakDone e) {
		synchronized (this) {
			// //logger.debug("Break Done {}", LoggerUtils. stackTrace());
			UIEventProcessor.uiAccess(this, this.uiEventBus, e,
			        () -> this.parentDialog.close());
		}
	}

	@Subscribe
	private void slaveBreakPause(UIEvent.BreakPaused e) {
		synchronized (this) {
			UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
				setEnablement();
			});
		}
	}

	@Subscribe
	private void slaveBreakStart(UIEvent.BreakStarted e) {
		synchronized (this) {
			if (e.isDisplayToggle()) {
				return;
			}
			UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
				if (!e.getPaused()) {
					setEnablement();
				} else {
					setEnablement();
				}
				setBreakValue(e.getBreakType());
			});
		}
	}

	private void startBreakIfNeeded(FieldOfPlay fop) {
		// don't start a break if already in a break
		if (fop.getState() == FOPState.INACTIVE || fop.getState() != FOPState.BREAK) {
			fop.getBreakTimer().setIndefinite();
			fop.setWeightAtLastStart(0);
			fop.fopEventPost(new FOPEvent.BreakStarted(BreakType.FIRST_SNATCH, CountdownType.INDEFINITE,
			        null, null, true,
			        this.getOrigin()));
		}
	}

	private void switchToDuration() {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}switchToDuration from {}", logPrefix(), LoggerUtils.whereFrom());
		}
		this.noCountdown.setVisible(false);
		this.waitText.setVisible(false);
		this.durationField.setVisible(true);
		this.minutes.setVisible(true);
		this.datePicker.setVisible(false);
		this.timePicker.setVisible(false);
		this.durationField.focus();
		this.durationField.setAutoselect(true);
		setEnablement();
		// setBreakTimerFromFields(false);
	}

	private void switchToIndefinite() {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}switchToIndefinite from {}", logPrefix(), LoggerUtils.stackTrace());
		}
		this.noCountdown.setVisible(false);
		this.waitText.setVisible(true);
		this.durationField.setVisible(false);
		this.minutes.setVisible(false);
		this.datePicker.setVisible(false);
		this.timePicker.setVisible(false);
		setEnablement();
		// setBreakTimerFromFields(true);
	}

	private void switchToNoCountdown() {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}switchToNoCountdown from {}", logPrefix(), LoggerUtils.whereFrom());
		}
		this.noCountdown.setVisible(true);
		this.waitText.setVisible(false);
		this.durationField.setVisible(false);
		this.minutes.setVisible(true);
		this.datePicker.setVisible(false);
		this.timePicker.setVisible(false);
		setEnablement();
		// setBreakTimerFromFields(true);
	}

	private void switchToTarget() {
		if (this.logger.isDebugEnabled()) {
			this.logger.debug("{}switchToTarget breaktype={} from {} ", logPrefix(), getBreakType(),
			        LoggerUtils.whereFrom());
		}
		this.noCountdown.setVisible(false);
		this.waitText.setVisible(false);
		this.durationField.setVisible(false);
		this.minutes.setVisible(false);
		this.datePicker.setVisible(true);
		this.timePicker.setVisible(true);
		this.timePicker.focus();
		setEnablement();
		if (getBreakType() == BreakType.BEFORE_INTRODUCTION) {
			computeDefaultTimeValues();
		}
		// setBreakTimerFromFields(false);
	}

	/**
	 * Set values based on current state of Field of Play.
	 *
	 * @return true if a break timer is running and not paused.
	 */
	/**
	 * @return
	 */
	private void syncWithFop() {
		final boolean[] running = new boolean[1]; // wrapper to allow value to be set from lambda
		{
			this.fop = getFop();
			FOPState fopState = this.fop.getState();
			IBreakTimer fopBreakTimer = this.fop.getBreakTimer();
			int fopLiveTimeRemaining = fopBreakTimer.liveTimeRemaining();
			Integer fopBreakDuration = fopBreakTimer.getBreakDuration();

			// logger.debug("syncWithFop {} {} {}", fopState,
			// fop.getBreakTimer().liveTimeRemaining(),fop.getBreakTimer().isRunning());

			running[0] = false;

			switch (fopState) {
				case BREAK:
				case INACTIVE:
					BreakType breakType2 = this.fop.getBreakType();
					if (breakType2 == BreakType.GROUP_DONE || fopState == FOPState.INACTIVE) {
						if (this.logger.isDebugEnabled()) {
								this.logger.debug("{}syncWithFOP: explicit BEFORE_INTRODUCTION", logPrefix());
						}
						breakType2 = BreakType.BEFORE_INTRODUCTION;
						this.countdownRadios.setValue(breakType2);
						computeDefaultTimeValues();
						setCountdownTypeValue(CountdownType.TARGET);
						setBreakType(breakType2);
						applyLateIntroduction();
						return;
					}

					setBreakValue(breakType2);
					CountdownType ct = this.fop.getCountdownType();
					setCountdownType(ct);
					if (ct == CountdownType.INDEFINITE) {
						fopLiveTimeRemaining = (int) DEFAULT_DURATION.toMillis();
					}

					// override from FOP
					setDurationFields(fopLiveTimeRemaining, fopBreakDuration);
					if (ct != null) {
						setCountdownTypeValue(ct);
					} else {
						setCountdownTypeValue(mapBreakTypeToDurationValue(this.getBreakType()));
					}

					if (breakType2 == BreakType.GROUP_DONE) {
						computeDefaultTimeValues();
						setCountdownTypeValue(CountdownType.TARGET);
					}
					break;
				default:
					break;
			}

		}
	}

}
