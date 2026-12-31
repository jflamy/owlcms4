/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.displays.scoreboards;

import java.util.Map;
import java.util.TreeMap;

import org.slf4j.LoggerFactory;

import com.google.common.eventbus.Subscribe;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.router.QueryParameters;
import app.owlcms.access.Access;
import app.owlcms.access.RequiresAccess;
import app.owlcms.access.TokenAccessible;
import com.vaadin.flow.router.Route;

import app.owlcms.apputils.queryparameters.DisplayParameters;
import app.owlcms.apputils.queryparameters.SoundParameters;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.displays.scoreboard.ResultsMedals;
import app.owlcms.displays.scoreboard.ResultsMultiRanks;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.i18n.Translator;
import app.owlcms.uievents.UIEvent;
import ch.qos.logback.classic.Logger;

@SuppressWarnings("serial")
@RequiresAccess(value = { Access.DISPLAYS, Access.STREAMING }, platformBound = true)
@TokenAccessible
@Route("displays/publicMultiRanks")

public class PublicMultiRanksPage extends AbstractResultsDisplayPage {

	Logger logger;
	Logger uiEventLogger;
	private ResultsMultiRanks resultsBoard;
	private ResultsMedals medalsBoard;
	protected UI ui;

	@Override
	public String getPageTitle() {
		String suffix = FieldOfPlay.getFopNameIfMultiple(getFop());
		return Translator.translate("ScoreboardMultiRanksTitle") + suffix;
	}

	public final ResultsMultiRanks getResultsBoard() {
		return this.resultsBoard;
	}

	@Subscribe
	public void reconcileDisplay(UIEvent e) {
		if (this.ui == null) {
			return;
		}
		this.ui.access(() -> showMedalsDuringCeremony(getMedalsBoard(), (Component) getBoard()));
	}

	@Override
	protected void init() {
		this.logger = (Logger) LoggerFactory.getLogger(PublicScoreboardPage.class);
		this.uiEventLogger = (Logger) LoggerFactory.getLogger("UI" + this.logger.getName());
		
		// each subclass must override this routine.
		// otherwise we end up with multiple instances of the Results board.
		ResultsMultiRanks board = new ResultsMultiRanks();
		this.setMedalsBoard(new ResultsMedals());
		this.setBoard(board);
		this.setResultsBoard(board);

		getMedalsBoard().setDownSilenced(true);
		getMedalsBoard().setDarkMode(board.isDarkMode());
		getMedalsBoard().setVideo(board.isVideo());
		getMedalsBoard().setPublicDisplay(board.isPublicDisplay());
		getMedalsBoard().setSingleReferee(board.isSingleReferee());
		getMedalsBoard().setAbbreviatedName(board.isAbbreviatedName());
		getMedalsBoard().setShowKgDelta(board.isShowKgDelta());
		getMedalsBoard().setShowKgLeader(board.isShowKgLeader());
		computeStylesDir(getMedalsBoard());

		this.ui = UI.getCurrent();

		// when navigating to the page, Vaadin will call setParameter+readParameters
		// these parameters will be applied.
		var initialMap = Map.of(
		        SoundParameters.SILENT, "true",
		        SoundParameters.DOWNSILENT, "true",
		        DisplayParameters.DARK, "true",
		        DisplayParameters.LEADERS, "true",
		        DisplayParameters.RECORDS, "true",
		        DisplayParameters.VIDEO, "false",
		        DisplayParameters.PUBLIC, "true",
		        SoundParameters.SINGLEREF, "false",
		        DisplayParameters.ABBREVIATED, Boolean.toString(FeatureSwitch.SHORT_SCOREBOARD_NAMES.isEffective()));
		var additionalMap = Map.of(
		        SoundParameters.LIVE_LIGHTS, Boolean.toString(!FeatureSwitch.NO_LIVE_LIGHTS.isEffective()),
		        SoundParameters.SHOW_DECLARATIONS, "false",
		        SoundParameters.CENTER_NOTIFICATIONS, Boolean.toString(FeatureSwitch.CENTER_ANNOUNCER_NOTIFICATIONS.isEffective()),
		        SoundParameters.START_ORDER, "false");
		Map<String, String> fullMap = new TreeMap<>();
		fullMap.putAll(initialMap);
		fullMap.putAll(additionalMap);
		setDefaultParameters(QueryParameters.simple(fullMap));
	}

	@Override
	protected void onAttach(AttachEvent attachEvent) {
		uiEventBusRegister(this, getFop());

		DisplayParameters board = (DisplayParameters) this.getBoard();
		board.setFop(getFop());
		getMedalsBoard().setFop(getFop());

		this.setResultsBoard((ResultsMultiRanks) board);
		this.setMedalsBoard(getMedalsBoard());

		this.addComponent((Component) board);
		this.addComponent(getMedalsBoard());
		showMedalsDuringCeremony(getMedalsBoard(), (Component) board);
	}

	@Override
	public void setShowKgDelta(boolean b) {
		super.setShowKgDelta(b);
		if (getMedalsBoard() != null) {
			getMedalsBoard().setShowKgDelta(b);
		}
	}

	@Override
	public void setShowKgLeader(boolean b) {
		super.setShowKgLeader(b);
		if (getMedalsBoard() != null) {
			getMedalsBoard().setShowKgLeader(b);
		}
	}

	private final ResultsMedals getMedalsBoard() {
		return this.medalsBoard;
	}

	private void setMedalsBoard(ResultsMedals medalsBoard) {
		this.medalsBoard = medalsBoard;
	}

	private void setResultsBoard(ResultsMultiRanks board) {
		this.resultsBoard = board;
	}

}
