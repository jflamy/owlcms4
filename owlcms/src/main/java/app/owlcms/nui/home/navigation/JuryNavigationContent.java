/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.home.navigation;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.OptionalParameter;
import com.vaadin.flow.router.QueryParameters;
import app.owlcms.access.Access;
import app.owlcms.access.RequiresAccess;
import app.owlcms.access.AccessUi;
import app.owlcms.access.AccountLandingPolicy;
import app.owlcms.access.AccountLandingPolicy.HomePage;
import com.vaadin.flow.router.Route;

import app.owlcms.apputils.queryparameters.FOPParameters;
import app.owlcms.data.competition.Competition;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.nui.home.HomeNavigationContent;
import app.owlcms.nui.referee.JuryKeypadContent;
import app.owlcms.nui.referee.JuryMobileContent;
import app.owlcms.nui.referee.RefContent;
import app.owlcms.nui.shared.BaseNavigationContent;
import app.owlcms.nui.shared.OwlcmsLayout;

/**
 * Selects a jury member device or the jury keypad for one field of play. It is also the home page of the jury accounts:
 * Jury Control for the Jury Chair, the member numbers for a jury member.
 */
@SuppressWarnings("serial")
@RequiresAccess(value = Access.JURY, platformBound = true)
@Route(value = "mobile/juryhome", layout = OwlcmsLayout.class)
public class JuryNavigationContent extends BaseNavigationContent implements HasDynamicTitle {
	private boolean platformSelected;

	@Override
	protected void onAttach(AttachEvent attachEvent) {
		super.onAttach(attachEvent);
		RefereeJuryStyles.ensureLoaded(attachEvent.getUI());
	}

	@Override
	public FlexLayout createMenuArea() {
		return new FlexLayout();
	}

	@Override
	public String getMenuTitle() {
		return Translator.translate("Jury");
	}

	@Override
	public String getPageTitle() {
		FieldOfPlay fop = getFop();
		return Translator.translate("Jury") + FieldOfPlay.getFopNameIfMultiple(fop);
	}

	@Override
	public void setHeaderContent() {
		super.setHeaderContent();
		// as a home page, it has the menu: Logout and My Account are only there
		getRouterLayout().setMenuVisible(homePage().isJury());
		getRouterLayout().setDrawerOpened(false);
	}

	@Override
	public void setParameter(BeforeEvent event, @OptionalParameter String parameter) {
		platformSelected = event.getLocation().getQueryParameters().getParameters().containsKey(FOPParameters.FOP)
		        || OwlcmsFactory.getFOPs().size() == 1;
		super.setParameter(event, parameter);
		buildContent();
	}

	private HomePage homePage() {
		return AccountLandingPolicy.homePage(getPrincipal());
	}

	private void buildContent() {
		removeAll();
		setMargin(false);
		setPadding(false);
		setSpacing(true);
		setWidthFull();
		addClassName("referee-jury-home");

		FieldOfPlay fop = platformSelected ? getFop() : null;
		ComboBox<FieldOfPlay> fopSelector = createFopSelector(fop);
		Div juryMemberActions = new Div();
		juryMemberActions.addClassNames("referee-jury-home-actions", "referee-jury-home-referees",
		        "referee-jury-home-jury");
		Div juryPresidentActions = new Div();
		juryPresidentActions.addClassNames("referee-jury-home-actions", "referee-jury-home-single-action",
		        "referee-jury-home-president");
		int jurySize = jurySize(fop);
		if (jurySize > 0) {
			// the Chair votes with a jury member login on another device
			int memberButtons = homePage() == HomePage.JURY_CHAIR
			        || !AccessUi.offers(getPrincipal(), JuryMobileContent.class, fop) ? 0 : jurySize;
			for (int juryMember = 1; juryMember <= memberButtons; juryMember++) {
				int selectedJuryMember = juryMember;
				Button juryMemberButton = createActionButton("Jury" + juryMember, VaadinIcon.GAVEL,
				        () -> navigateTo(JuryMobileContent.class, "num", Integer.toString(selectedJuryMember)));
				juryMemberButton.setEnabled(platformSelected);
				juryMemberActions.add(juryMemberButton);
			}
		}
		// Jury Control sets the jury size of the platform, up to the competition jury size. When the platform is at 0,
		// Jury Control is where to change it; when the competition is at 0, there is nothing to control.
		int competitionJurySize = Competition.getCurrent().getEffectiveJurySize();
		if (jurySize > 0 || competitionJurySize > 0) {
			Button juryPresidentButton = createActionButton("Jury_Keypad", VaadinIcon.KEYBOARD,
			        () -> navigateTo(JuryKeypadContent.class));
			juryPresidentButton.setEnabled(platformSelected);
			juryPresidentButton.setVisible(AccessUi.offers(getPrincipal(), JuryKeypadContent.class, fop));
			juryPresidentActions.add(juryPresidentButton);
		}

		juryMemberActions.setVisible(juryMemberActions.getChildren().findAny().isPresent());

		Paragraph noJury = new Paragraph();
		if (jurySize == 0 && competitionJurySize == 0) {
			noJury.setText(Translator.translate("Jury.NoJuryCompetition", Translator.translate("Competition.RulesTab")));
		} else if (jurySize == 0 && fop != null) {
			noJury.setText(Translator.translate("Jury.NoJuryPlatform", Translator.translate("Jury_Keypad")));
		}
		noJury.setVisible(!noJury.getText().isEmpty());

		Button back = new Button(Translator.translate("Referees"),
		        event -> UI.getCurrent().navigate(RefereeNavigationContent.class));
		back.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
		back.setVisible(AccessUi.offers(getPrincipal(), RefContent.class, fop));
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
		// already at home
		mobileButton.setVisible(!homePage().isJury());
		managementHome.setVisible(!homePage().isJury());
		Div navigationActions = new Div(back, scoreboardsButton, picturesButton, mobileButton, managementHome);
		navigationActions.addClassName("referee-jury-home-navigation");
		add(fopSelector, noJury, juryMemberActions, juryPresidentActions, RefereeJuryStyles.verticalFiller(),
		        navigationActions);
	}

	private ComboBox<FieldOfPlay> createFopSelector(FieldOfPlay selectedFop) {
		ComboBox<FieldOfPlay> fopSelector = new ComboBox<>(Translator.translate("CompetitionPlatform"));
		List<FieldOfPlay> fops = AccessUi.selectableFops(getPrincipal(), Set.of(Access.JURY));
		fopSelector.setItems(fops);
		fopSelector.setItemLabelGenerator(FieldOfPlay::getName);
		fopSelector.setPlaceholder(Translator.translate("SelectPlatform"));
		fopSelector.setValue(fops.contains(selectedFop) ? selectedFop : null);
		fopSelector.setWidthFull();
		fopSelector.setReadOnly(AccessUi.fopSelectorReadOnly(getPrincipal(), Set.of(Access.JURY), fops));
		fopSelector.addClassName("referee-jury-home-platform-selector");
		fopSelector.addValueChangeListener(event -> {
			if (event.isFromClient() && event.getValue() != null) {
				UI.getCurrent().navigate(JuryNavigationContent.class,
				        QueryParameters.simple(Map.of("fop", event.getValue().getName())));
			}
		});
		return fopSelector;
	}

	private int jurySize(FieldOfPlay fop) {
		if (fop != null) {
			return fop.getJurySize();
		}
		return OwlcmsFactory.getFOPs().stream().mapToInt(FieldOfPlay::getJurySize).max().orElse(0);
	}

	private Button createActionButton(String labelKey, VaadinIcon icon, Runnable action) {
		Button button = new Button(Translator.translate(labelKey), event -> action.run());
		button.setIcon(icon.create());
		button.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_LARGE);
		button.setWidthFull();
		button.getStyle().set("min-height", "4.5rem");
		return button;
	}

	private void navigateTo(Class<? extends com.vaadin.flow.component.Component> target, String... additionalParameters) {
		FieldOfPlay fop = getFop();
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

	private void navigateToScoreboards() {
		if (getFop() == null) {
			UI.getCurrent().navigate(MobileScoreboardsNavigationContent.class);
		} else {
			navigateTo(MobileScoreboardsNavigationContent.class);
		}
	}
}