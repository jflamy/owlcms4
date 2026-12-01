/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.lifting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.LoggerFactory;

import com.github.appreciated.layout.FlexibleGridLayout;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import app.owlcms.access.Access;
import app.owlcms.access.RequiresAccess;
import app.owlcms.access.AccessUi;
import com.vaadin.flow.router.Route;

import app.owlcms.apputils.DebugUtils;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.nui.home.HomeNavigationContent;
import app.owlcms.nui.home.navigation.JuryNavigationContent;
import app.owlcms.nui.home.navigation.RefereeNavigationContent;
import app.owlcms.nui.referee.JuryKeypadContent;
import app.owlcms.nui.shared.BaseNavigationContent;
import app.owlcms.nui.shared.NavigationPage;
import app.owlcms.nui.shared.OwlcmsLayout;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;

/**
 * The Class LiftingNavigationContent.
 */
@SuppressWarnings("serial")
@RequiresAccess({ Access.ANNOUNCER, Access.SPEAKER, Access.MARSHAL, Access.TIMEKEEPER,
        Access.TC, Access.JURY, Access.REFEREE, Access.WEIGHIN })
@Route(value = "lifting", layout = OwlcmsLayout.class)
public class LiftingNavigationContent extends BaseNavigationContent implements NavigationPage, HasDynamicTitle {

	final private static Logger logger = (Logger) LoggerFactory.getLogger(LiftingNavigationContent.class);
	static {
		logger.setLevel(Level.INFO);
	}
	Map<String, List<String>> urlParameterMap = new HashMap<>();

	/**
	 * Competition Group Navigation
	 */
	public LiftingNavigationContent() {
		DebugUtils.gc();
	}

	@Override
	public String getMenuTitle() {
		return Translator.translate("RunLiftingGroup");
	}

	@Override
	public String getPageTitle() {
		String suffix = FieldOfPlay.getFopNameIfMultiple(getFop());
		return Translator.translate("ShortTitle.Lifting") + suffix;
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see app.owlcms.nui.home.BaseNavigationContent#createTopBarFopField(java.lang. String, java.lang.String)
	 */
	@Override
	protected HorizontalLayout createMenuBarFopField(String label, String placeHolder) {
		NativeLabel fopLabel = new NativeLabel(label);
		formatLabel(fopLabel);

		ComboBox<FieldOfPlay> fopSelect = createFopSelect(placeHolder);
		FieldOfPlay currentFop = getFop();
		if (currentFop == null) {
			currentFop = OwlcmsSession.getFop();
		}
		if (currentFop == null) {
			currentFop = OwlcmsFactory.getDefaultFOP();
		}
		fopSelect.setValue(currentFop);
		fopSelect.addValueChangeListener(e -> {
			setFop(e.getValue());
			OwlcmsSession.setFop(e.getValue());
			updateURLLocation(getLocationUI(), getLocation(), null);
		});

		HorizontalLayout fopField = new HorizontalLayout(fopLabel, fopSelect);
		fopField.setAlignItems(Alignment.CENTER);
		return fopField;
	}

	@Override
	protected void onAttach(AttachEvent attachEvent) {

		super.onAttach(attachEvent);

		logger.trace("LiftingNavigationContent onAttach start");

		Button weighIn = openInNewTabNoParam(WeighinContent.class, Translator.translate("WeighIn_Title"));
		weighIn.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SUCCESS);
		weighIn.setIcon(new Icon(VaadinIcon.SCALE));
		// weighIn.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		FlexibleGridLayout grid3 = HomeNavigationContent.navigationGrid(weighIn);
		doGroup(Translator.translate("WeighIn_Title"), grid3, this);

		Button announcer = AccessUi.canOpen(getPrincipal(), AnnouncerContent.class, getFop())
		        ? openInNewTabWithFop(AnnouncerContent.class, Translator.translate("Announcer"))
		        : openInNewTabWithFop(PassiveAnnouncerContent.class, Translator.translate("Announcer"));
		announcer.setIcon(new Icon(VaadinIcon.MICROPHONE));
		announcer.setTabIndex(2);
		announcer.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SUCCESS);
		announcer.setThemeName(FOP, isAttached());
		Button marshall = openInNewTabWithFop(MarshallContent.class, Translator.translate("Marshall"));
		Button timekeeper = openInNewTabWithFop(TimekeeperContent.class, Translator.translate("Timekeeper"));
		Button technical = openInNewTabWithFop(TCContent.class, Translator.translate("PlatesCollarBarbell"));

		VerticalLayout intro = new VerticalLayout();
		addP(intro, Translator.translate("AnnouncerSelectsGroup") + Translator.translate("ChangesGroupEverywhere")
		        + Translator.translate("AnnouncerEtc"));
		intro.setVisible(!Config.getCurrent().isAccountsMode());
		intro.getStyle().set("margin-bottom", "0");

		List<Button> operationalButtons = new ArrayList<>(List.of(announcer, marshall, timekeeper, technical));
		if (FeatureSwitch.COMPETITION_DIRECTOR_PAGE.isEffective()
		        && AccessUi.canOpen(getPrincipal(), CompetitionDirectorContent.class, getFop())) {
			Button director = openInNewTabWithFop(CompetitionDirectorContent.class, Translator.translate("CompetitionDirector"));
			director.setIcon(new Icon(VaadinIcon.USER_STAR));
			director.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SUCCESS);
			operationalButtons.add(1, director);
		}
		FlexibleGridLayout grid1 = HomeNavigationContent.navigationGrid(operationalButtons.toArray(new Button[0]));
		doGroup(Translator.translate("Scoreboard.LiftingOrder"), intro, grid1, this);

		Button referee = openInNewTabWithFop(RefereeNavigationContent.class, Translator.translate("Referee_Mobile_Device"));
		Button juryMobile = openInNewTabWithFop(JuryNavigationContent.class, Translator.translate("JuryMember_Mobile_Device"));
		Button juryKeypad = openInNewTabWithFop(JuryKeypadContent.class, Translator.translate("Jury_Keypad"));
		Button testing = openInNewTabWithFop(TestingContent.class, Translator.translate("TestButtons.Title"));
		juryKeypad.getStyle().set("grid-column", "1");
		FlexibleGridLayout grid2 = HomeNavigationContent.navigationGrid(
		        referee, testing, juryKeypad, juryMobile);
		doGroup(Translator.translate("Referees_Jury"), grid2, this);

		Button medalCeremony = openInNewTabWithFop(MedalCeremonyContent.class, Translator.translate("PublicMsg.Medals"));
		medalCeremony.setIcon(new Icon(VaadinIcon.TROPHY));
		FlexibleGridLayout medalCeremonyGrid = HomeNavigationContent.navigationGrid(medalCeremony);
		doGroup(Translator.translate("PublicMsg.Medals"), medalCeremonyGrid, this);
	}
}
