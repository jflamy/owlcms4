/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.displays.scoreboards;

import java.util.List;
import java.util.Map;

import org.slf4j.LoggerFactory;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Location;

import app.owlcms.apputils.queryparameters.DisplayParameters;
import app.owlcms.apputils.queryparameters.DisplayParametersReader;
import app.owlcms.apputils.queryparameters.ResultsParameters;
import app.owlcms.apputils.queryparameters.SoundParameters;
import app.owlcms.displays.options.DisplayOptions;
import app.owlcms.displays.scoreboard.ResultsMedals;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.nui.displays.AbstractDisplayPage;
import app.owlcms.nui.displays.SoundEntries;
import app.owlcms.nui.shared.SafeEventBusRegistration;
import ch.qos.logback.classic.Logger;

/**
 * Wrapper class to wrap a board as navigable page, to store the board display options, and to present an option editing dialog.
 *
 * @author jflamy
 *
 */
@SuppressWarnings("serial")

public abstract class AbstractResultsDisplayPage extends AbstractDisplayPage
        implements SoundEntries, DisplayParametersReader, HasDynamicTitle, SafeEventBusRegistration {

	private static final int DEBOUNCE = 50;
	Logger logger = (Logger) LoggerFactory.getLogger(AbstractResultsDisplayPage.class);
	private long now;
	private long lastShortcut;

	public AbstractResultsDisplayPage() {
		// intentionally empty; init() will be invoked as required.
	}

	@Override
	public boolean isIgnoreGroupFromURL() {
		// Results pages (medals, rankings) need to respect the group parameter
		return false;
	}

	@Override
	public Map<String, List<String>> readParams(Location location, Map<String, List<String>> parametersMap) {
		// DECISION_SECTION must not be among the static defaults set in init(): its default depends
		// on public/video, which are only known after super.readParams, and an explicit URL value
		// equal to a static default would be stripped before we get here.
		Map<String, List<String>> params = super.readParams(location, parametersMap);
		setDefaultParamValue(DECISION_SECTION, Boolean.toString(isDefaultDecisionSection()));
		processBooleanParam(params, DECISION_SECTION, (v) -> switchDecisionSection(v, false));
		setDefaultParamValue(SHOW_KG_DELTA, Boolean.toString(isDefaultShowKgDelta()));
		processBooleanParam(params, SHOW_KG_DELTA, (v) -> switchShowKgDelta(v, false));
		setDefaultParamValue(SHOW_KG_LEADER, Boolean.toString(isDefaultShowKgLeader()));
		processBooleanParam(params, SHOW_KG_LEADER, (v) -> switchShowKgLeader(v, false));
		setUrlParameterMap(params);
		return params;
	}

	/**
	 * @see app.owlcms.apputils.queryparameters.DisplayParameters#addDialogContent(com.vaadin.flow.component.Component,
	 *      com.vaadin.flow.component.orderedlayout.VerticalLayout)
	 */
	@Override
	public void addDialogContent(Component target, VerticalLayout vl) {
		DisplayOptions.addLightingEntries(vl, target, this);
		DisplayOptions.addRule(vl);
		DisplayOptions.addSoundEntries(vl, target, this);
		DisplayOptions.addRule(vl);
		// DisplayOptions.addSwitchableEntries(vl, target, this);
		// DisplayOptions.addRule(vl);
		DisplayOptions.addSectionEntries(vl, target, this);
		DisplayOptions.addRule(vl);
		DisplayOptions.addSizingEntries(vl, target, this);

		registerKeyboardShortcuts();
	}

	@Override
	public void addKeyboardShortcuts() {
		UI.getCurrent().addShortcutListener(() -> {
			this.now = System.currentTimeMillis();
			if (this.now - this.lastShortcut > DEBOUNCE) {
				setEmFontSize(getEmFontSize() + 0.005);
			}
			this.lastShortcut = this.now;
		}, Key.ARROW_UP);
		UI.getCurrent().addShortcutListener(() -> {
			this.now = System.currentTimeMillis();
			if (this.now - this.lastShortcut > DEBOUNCE) {
				setEmFontSize(getEmFontSize() - 0.005);
			}
			this.lastShortcut = this.now;
		}, Key.ARROW_DOWN);
		UI.getCurrent().addShortcutListener(() -> {
			this.now = System.currentTimeMillis();
			if (this.now - this.lastShortcut > DEBOUNCE) {
				setTeamWidth(getTeamWidth() + 0.5);
			}
			this.lastShortcut = this.now;
		}, Key.ARROW_RIGHT);
		UI.getCurrent().addShortcutListener(() -> {
			this.now = System.currentTimeMillis();
			if (this.now - this.lastShortcut > DEBOUNCE) {
				setTeamWidth(getTeamWidth() - 0.5);
			}
			this.lastShortcut = this.now;
		}, Key.ARROW_LEFT);
	}

	@Override
	public Double getEmFontSize() {
		if (super.getEmFontSize() == null) {
			return 1.0D;
		}
		return super.getEmFontSize();
	}

	@Override
	public Double getTeamWidth() {
		if (super.getTeamWidth() == null) {
			return 12.0D;
		}
		return super.getTeamWidth();
	}

	@Override
	public void pushEmSize(Element element) {
		Double emFontSize = getEmFontSize();
		pushEmSize(element, emFontSize);
	}
	
	public void pushEmSize(Element element, Double size) {
		String formattedEm = null;
		Double emFontSize = size;
		if (emFontSize != null) {
			emFontSize = emFontSize <= 0.0 ? 0.0 : emFontSize;
			formattedEm = ResultsParameters.formatEN_US.format(emFontSize);
			getLogger().debug("A pushing em {} {}",element.getTag(), emFontSize);
			element.setProperty("sizeOverride", " --tableFontSize:" + formattedEm + "em;");
		}
	}
	
	@Override
	public void pushTeamWidth(Element element) {
		Double teamWidth = getTeamWidth();
		pushTeamWidth(element, teamWidth);
	}

	public void pushTeamWidth(Element element, Double size) {
		if (size != null) {
			Double teamWidth = size <= 0.0 ? 0.0 : size;
			String formattedTW = ResultsParameters.formatEN_US.format(teamWidth);
			element.setProperty("twOverride", "--clubWidth:" + formattedTW + "em;");
		} else {
			element.setProperty("twOverride", "");
		}
	}

	/**
	 * A public scoreboard shows the medals for as long as the medal ceremony is under way, whatever the session and the
	 * break of the platform; it is also right when the page is opened or reloaded during the ceremony.
	 */
	protected void showMedalsDuringCeremony(ResultsMedals medalsBoard, Component resultsBoard) {
		FieldOfPlay fop = getFop();
		if (fop == null || !isAttached()) {
			return;
		}
		boolean medals = fop.getActiveCeremony() != null && fop.getActiveCeremony().isMedals();
		if (medals) {
			// the options can have been changed since the page was opened
			DisplayParameters source = (DisplayParameters) getBoard();
			medalsBoard.setDownSilenced(true);
			medalsBoard.setDarkMode(source.isDarkMode());
			medalsBoard.setVideo(source.isVideo());
			medalsBoard.setPublicDisplay(source.isPublicDisplay());
			medalsBoard.setSingleReferee(((SoundParameters) getBoard()).isSingleReferee());
			medalsBoard.setAbbreviatedName(source.isAbbreviatedName());
			medalsBoard.setShowKgDelta(source.isShowKgDelta());
			medalsBoard.setShowKgLeader(source.isShowKgLeader());
			medalsBoard.setTeamWidth(source.getTeamWidth());
			medalsBoard.setEmFontSize(source.getEmFontSize());
			computeStylesDir(medalsBoard);
		}
		medalsBoard.getStyle().set("display", medals ? "block" : "none");
		resultsBoard.getElement().getStyle().set("display", medals ? "none" : "block");
		if (medals) {
			medalsBoard.syncWithFOP(fop);
		}
	}

	@Override
	protected abstract void init();

}
