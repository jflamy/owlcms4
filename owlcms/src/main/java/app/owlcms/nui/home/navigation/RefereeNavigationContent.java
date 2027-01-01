/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.home.navigation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.OptionalParameter;
import com.vaadin.flow.router.QueryParameters;
import app.owlcms.access.AccessUi;
import app.owlcms.access.Access;
import app.owlcms.access.RequiresAccess;
import com.vaadin.flow.router.Route;

import app.owlcms.apputils.queryparameters.FOPParameters;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.nui.lifting.TimekeeperContent;
import app.owlcms.nui.referee.RefContent;
import app.owlcms.nui.home.HomeNavigationContent;
import app.owlcms.nui.shared.BaseNavigationContent;
import app.owlcms.nui.shared.OwlcmsLayout;

/**
 * Mobile-first launcher for referee, timekeeper, and jury devices.
 */
@SuppressWarnings("serial")
@RequiresAccess(value = { Access.REFEREE, Access.JURY }, platformBound = true)
@Route(value = "mobile/refjury", layout = OwlcmsLayout.class)
public class RefereeNavigationContent extends BaseNavigationContent implements HasDynamicTitle {

	/** The page each button opens. */
	private final Map<Button, Class<? extends Component>> fopActions = new LinkedHashMap<>();
	private ComboBox<FieldOfPlay> fopSelector;
	private boolean platformSelected;

	public RefereeNavigationContent() {
		setMargin(false);
		setPadding(false);
		setSpacing(true);
		setWidthFull();
		addClassName("referee-jury-home");
	}

	@Override
	protected void onAttach(AttachEvent attachEvent) {
		super.onAttach(attachEvent);
		RefereeJuryStyles.ensureLoaded(attachEvent.getUI());
	}

	@Override
	public void setParameter(BeforeEvent event, @OptionalParameter String parameter) {
		platformSelected = event.getLocation().getQueryParameters().getParameters().containsKey(FOPParameters.FOP)
		        || OwlcmsFactory.getFOPs().size() == 1;
		super.setParameter(event, parameter);
		buildContent();
	}

	private void buildContent() {
		removeAll();
		fopActions.clear();

		fopSelector = createFopSelector();
		Div timekeeperActions = new Div();
		timekeeperActions.addClassNames("referee-jury-home-actions", "referee-jury-home-single-action",
		        "referee-jury-home-timekeeper");
		Div refereeActions = new Div();
		refereeActions.addClassNames("referee-jury-home-actions", "referee-jury-home-referees");

		Button timekeeper = createActionButton("Timekeeper", VaadinIcon.CLOCK, TimekeeperContent.class,
		        () -> navigateTo(TimekeeperContent.class));
		timekeeper.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
		timekeeperActions.add(timekeeper);
		for (int refereeNumber = 1; refereeNumber <= 3; refereeNumber++) {
			int selectedReferee = refereeNumber;
			refereeActions.add(createActionButton("Referee" + refereeNumber, VaadinIcon.GAVEL, RefContent.class,
			        () -> navigateTo(RefContent.class, "num", Integer.toString(selectedReferee))));
		}

		FieldOfPlay fop = platformSelected ? getFop() : null;
		Button juryButton = new Button(Translator.translate("Jury"), event -> navigateToJuryHome());
		juryButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
		juryButton.setVisible(AccessUi.offers(getPrincipal(), JuryNavigationContent.class, fop));
		Button scoreboardsButton = new Button(Translator.translate("Scoreboards"),
		        event -> navigateToScoreboards());
		scoreboardsButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
		scoreboardsButton.setVisible(
		        AccessUi.offers(getPrincipal(), MobileScoreboardsNavigationContent.class, fop));
		Button picturesButton = new Button(Translator.translate("Pictures"),
		        event -> UI.getCurrent().getPage().setLocation("/pictures"));
		picturesButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
		Button mobileButton = new Button(Translator.translate("Mobile"),
		        event -> UI.getCurrent().navigate(MobileNavigationContent.class));
		mobileButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

		Button managementHome = new Button(Translator.translate("Home"),
		        event -> UI.getCurrent().navigate(HomeNavigationContent.class));
		managementHome.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
		Div navigationActions = new Div(juryButton, scoreboardsButton, picturesButton, mobileButton, managementHome);
		navigationActions.addClassName("referee-jury-home-navigation");

		add(fopSelector, refereeActions, timekeeperActions, RefereeJuryStyles.verticalFiller(), navigationActions);

		fopSelector.addValueChangeListener(event -> updateActions(event.getValue()));
		if (fop == null && OwlcmsFactory.getFOPs().size() == 1) {
			fop = OwlcmsFactory.getFOPs().iterator().next();
		}
		if (fop != null) {
			fopSelector.setValue(fop);
		} else {
			updateActions(null);
		}
	}

	@Override
	public FlexLayout createMenuArea() {
		return new FlexLayout();
	}

	@Override
	public String getMenuTitle() {
		return Translator.translate("Referees");
	}

	@Override
	public String getPageTitle() {
		return Translator.translate("Referees");
	}

	@Override
	public void setHeaderContent() {
		super.setHeaderContent();
		getRouterLayout().setMenuVisible(false);
		getRouterLayout().setDrawerOpened(false);
	}

	private Button createActionButton(String labelKey, VaadinIcon icon, Class<? extends Component> target,
	        Runnable action) {
		Button button = new Button(Translator.translate(labelKey), event -> action.run());
		button.setIcon(icon.create());
		button.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_LARGE);
		button.setWidthFull();
		button.getStyle().set("min-height", "4.5rem");
		fopActions.put(button, target);
		return button;
	}

	/**
	 * Displays are a secondary use of the device, so they do not get the primary emphasis given to
	 * the refereeing buttons. They show the current attempt bar, as warmup room displays do.
	 */
	private ComboBox<FieldOfPlay> createFopSelector() {
		ComboBox<FieldOfPlay> fopSelector = new ComboBox<>(Translator.translate("CompetitionPlatform"));
		List<FieldOfPlay> fops = AccessUi.selectableFops(getPrincipal(), Set.of(Access.REFEREE, Access.JURY));
		fopSelector.setItems(fops);
		fopSelector.setItemLabelGenerator(FieldOfPlay::getName);
		fopSelector.setPlaceholder(Translator.translate("SelectPlatform"));
		fopSelector.setRequiredIndicatorVisible(fops.size() > 1);
		fopSelector.setWidthFull();
		fopSelector.setReadOnly(AccessUi.fopSelectorReadOnly(getPrincipal(), Set.of(Access.REFEREE, Access.JURY), fops));
		fopSelector.addClassName("referee-jury-home-platform-selector");
		return fopSelector;
	}

	private void navigateTo(Class<? extends Component> target, String... additionalParameters) {
		FieldOfPlay fop = selectedFop();
		if (fop == null) {
			return;
		}
		Map<String, String> parameters = new java.util.HashMap<>();
		parameters.put("fop", fop.getName());
		for (int index = 0; index < additionalParameters.length; index += 2) {
			parameters.put(additionalParameters[index], additionalParameters[index + 1]);
		}
		UI.getCurrent().navigate(target, QueryParameters.simple(parameters));
	}

	private void navigateToJuryHome() {
		FieldOfPlay fop = selectedFop();
		if (fop == null) {
			UI.getCurrent().navigate(JuryNavigationContent.class);
		} else {
			navigateTo(JuryNavigationContent.class);
		}
	}

	private void navigateToScoreboards() {
		FieldOfPlay fop = selectedFop();
		if (fop == null) {
			UI.getCurrent().navigate(MobileScoreboardsNavigationContent.class);
		} else {
			navigateTo(MobileScoreboardsNavigationContent.class);
		}
	}

	private FieldOfPlay selectedFop() {
		return fopSelector.getValue();
	}

	private void updateActions(FieldOfPlay fop) {
		boolean enabled = fop != null;
		fopActions.forEach((action, target) -> {
			action.setEnabled(enabled);
			action.setVisible(AccessUi.offers(getPrincipal(), target, fop));
		});
	}
}