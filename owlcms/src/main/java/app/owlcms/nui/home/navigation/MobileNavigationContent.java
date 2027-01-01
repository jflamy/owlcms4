/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.home.navigation;

import java.util.Map;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.OptionalParameter;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;

import app.owlcms.access.Access;
import app.owlcms.access.AccessUi;
import app.owlcms.access.RequiresAccess;
import app.owlcms.apputils.queryparameters.FOPParameters;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.nui.home.HomeNavigationContent;
import app.owlcms.nui.referee.RefContent;
import app.owlcms.nui.shared.BaseNavigationContent;
import app.owlcms.nui.shared.OwlcmsLayout;

@SuppressWarnings("serial")
@RequiresAccess(value = { Access.REFEREE, Access.JURY, Access.DISPLAYS, Access.STREAMING })
@Route(value = "mobile", layout = OwlcmsLayout.class)
public class MobileNavigationContent extends BaseNavigationContent implements HasDynamicTitle {

	private boolean platformSelected;

	public MobileNavigationContent() {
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
		setMargin(false);
		setPadding(false);
		setSpacing(true);
		setWidthFull();

		Div navigationActions = new Div();
		navigationActions.addClassName("referee-jury-home-actions");
		navigationActions.addClassName("mobile-launcher-actions");

		FieldOfPlay fop = platformSelected ? getFop() : null;
		Button referees = createNavigationButton("Referees", VaadinIcon.GAVEL, () -> navigateToReferees());
		referees.setVisible(AccessUi.offers(getPrincipal(), RefContent.class, fop));
		Button jury = createNavigationButton("Jury", VaadinIcon.GAVEL, () -> navigateToJury());
		jury.setVisible(AccessUi.offers(getPrincipal(), JuryNavigationContent.class, fop));
		Button scoreboards = createNavigationButton("Scoreboards", VaadinIcon.TROPHY, () -> navigateToScoreboards());
		scoreboards.setVisible(AccessUi.offers(getPrincipal(), MobileScoreboardsNavigationContent.class, fop));
		navigationActions.add(referees, jury, scoreboards,
		        createNavigationButton("Pictures", VaadinIcon.CAMERA,
		                () -> UI.getCurrent().getPage().setLocation("/pictures")));

		Button homeButton = new Button(Translator.translate("Home"),
		        event -> UI.getCurrent().navigate(HomeNavigationContent.class));
		homeButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
		Div footer = new Div(homeButton);
		footer.addClassName("mobile-launcher-footer");

		add(navigationActions, footer);
	}

	private Button createNavigationButton(String labelKey, VaadinIcon icon, Runnable action) {
		Button button = new Button(Translator.translate(labelKey), event -> action.run());
		button.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_LARGE);
		button.setIcon(icon.create());
		button.setWidthFull();
		button.getStyle().set("min-height", "4.5rem");
		return button;
	}

	private void navigateToReferees() {
		FieldOfPlay fop = getFop();
		if (!platformSelected || fop == null) {
			UI.getCurrent().navigate(RefereeNavigationContent.class);
		} else {
			UI.getCurrent().navigate(RefereeNavigationContent.class,
			        QueryParameters.simple(Map.of(FOPParameters.FOP, fop.getName())));
		}
	}

	private void navigateToJury() {
		FieldOfPlay fop = getFop();
		if (!platformSelected || fop == null) {
			UI.getCurrent().navigate(JuryNavigationContent.class);
		} else {
			UI.getCurrent().navigate(JuryNavigationContent.class,
			        QueryParameters.simple(Map.of(FOPParameters.FOP, fop.getName())));
		}
	}

	private void navigateToScoreboards() {
		FieldOfPlay fop = getFop();
		if (!platformSelected || fop == null) {
			UI.getCurrent().navigate(MobileScoreboardsNavigationContent.class);
		} else {
			UI.getCurrent().navigate(MobileScoreboardsNavigationContent.class,
			        QueryParameters.simple(Map.of(FOPParameters.FOP, fop.getName())));
		}
	}

	@Override
	public FlexLayout createMenuArea() {
		return new FlexLayout();
	}

	@Override
	public String getMenuTitle() {
		return Translator.translate("Mobile");
	}

	@Override
	public String getPageTitle() {
		return Translator.translate("Mobile");
	}

	@Override
	public void setHeaderContent() {
		super.setHeaderContent();
		getRouterLayout().setMenuVisible(false);
		getRouterLayout().setDrawerOpened(false);
	}
}
