/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.preparation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.LoggerFactory;

import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.formlayout.FormLayout.ResponsiveStep;
import com.vaadin.flow.component.html.Hr;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.shared.Tooltip;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;

import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.agegroup.AgeGroupRepository;
import app.owlcms.data.agegroup.ChampionshipRepository;
import app.owlcms.data.agegroup.ChampionshipType;
import app.owlcms.data.agegroup.MedalPolicy;
import app.owlcms.data.agegroup.TeamPointsPolicy;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.athleteSort.RankingConfig;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.config.TcrrCompliance;
import app.owlcms.i18n.Translator;
import app.owlcms.nui.results.ScoringSystemSelect;
import ch.qos.logback.classic.Logger;

@SuppressWarnings("serial")
public class ChampionshipDetailsForm extends VerticalLayout {
	private static final Logger logger = (Logger) LoggerFactory.getLogger(ChampionshipDetailsForm.class);

	private static final String SUM_OF_POINTS = "Championship.sumOfPoints";
	private static final String SUM_OF_SCORES = "Championship.sumOfScores";
	private static final String MIXED_SELECTION_EXPLICIT = "mixedSelection.explicit";
	private static final String MIXED_SELECTION_OVERALL = "mixedSelection.overall";
	private static final String MIXED_SELECTION_COMBINED = "mixedSelection.combined";
	private static final String MIXED_SELECTION_PER_GENDER = "mixedSelection.perGender";

	private final Championship championship;
	private Supplier<Boolean> validateHandler = () -> true;
	private Runnable writeHandler = () -> {};

	public ChampionshipDetailsForm(Championship championship) {
		this.championship = championship;
		setPadding(false);
		setSpacing(false);
		getStyle().set("--vaadin-form-item-label-width", "18em");

		boolean templateMode = championship.isCompetitionTemplate();
		List<String> teamMethodItems = List.of(SUM_OF_POINTS, SUM_OF_SCORES);

		FormLayout typeLayout = new FormLayout();
		typeLayout.setResponsiveSteps(new ResponsiveStep("0", 2));

		TextField nameField = new TextField();
		nameField.setValue(templateMode ? Championship.COMPETITION_TEMPLATE_NAME : championship.getName());
		nameField.setRequiredIndicatorVisible(true);
		nameField.setEnabled(!templateMode);
		nameField.setValueChangeMode(ValueChangeMode.ON_CHANGE);
		nameField.addValueChangeListener(e -> {
			if (e.isFromClient()) {
				validateChampionshipName(nameField, e.getValue() != null ? e.getValue().trim() : "", templateMode);
			}
		});
		typeLayout.addFormItem(nameField, Translator.translate("Name"));

		ComboBox<ChampionshipType> typeField = new ComboBox<>();
		typeField.setItems(ChampionshipType.selectableValues());
		typeField.setItemLabelGenerator(type -> Translator.translate(type.labelKey()));
		typeField.setValue(championship.getType());
		typeField.setEnabled(!templateMode);
		typeField.setWidthFull();
		FormLayout.FormItem typeItem = typeLayout.addFormItem(typeField, Translator.translate("Championship.Type"));
		typeLayout.setColspan(typeItem, 2);

		if (!templateMode) {
			add(typeLayout);
			add(createSeparator());
		}

		FormLayout medalsLayout = new FormLayout();
		medalsLayout.setResponsiveSteps(new ResponsiveStep("0", 1), new ResponsiveStep("900px", 2));

		NativeLabel medalsTitle = new NativeLabel(Translator.translate("Championship.Medals"));
		medalsTitle.getStyle().set("font-weight", "bold");
		medalsLayout.add(medalsTitle);
		medalsLayout.setColspan(medalsTitle, 2);

		RadioButtonGroup<TeamPointsPolicy> teamPointsPolicyField = new RadioButtonGroup<>();
		teamPointsPolicyField.setItems(TeamPointsPolicy.allowedFor(championship.getMedalPolicy()));
		teamPointsPolicyField.setItemLabelGenerator(policy -> Translator.translate(policy.labelKey()));
		teamPointsPolicyField.setValue(championship.getTeamPointsPolicy());
		teamPointsPolicyField.setWidthFull();

		RadioButtonGroup<MedalPolicy> medalPolicyField = new RadioButtonGroup<>();
		medalPolicyField.setItems(MedalPolicy.values());
		medalPolicyField.setItemLabelGenerator(policy -> Translator.translate(policy.labelKey()));
		medalPolicyField.setValue(championship.getMedalPolicy());
		medalPolicyField.setWidthFull();
		medalsLayout.addFormItem(medalPolicyField, Translator.translate("Championship.MedalPolicy"));

		ScoringSystemSelect scoringSystemField = createMedalScoringSelect();
		scoringSystemField.setRanking(medalScoringForDisplay(championship.getScoringSystem()));
		scoringSystemField.setEnabled(championship.getMedalPolicy() == MedalPolicy.TOTAL_ONLY);
		FormLayout.FormItem scoringSystemItem = medalsLayout.addFormItem(scoringSystemField,
		        Translator.translate("Championship.totalMedalScoring"));
		scoringSystemItem.setVisible(championship.getMedalPolicy().includesTotal());

		Checkbox qualifyingTotalRequiredForMedalsField = new Checkbox(
		        Translator.translate("Championship.qualifyingTotalRequiredForMedals"),
		        championship.isQualifyingTotalRequiredForMedals());
		medalsLayout.add(qualifyingTotalRequiredForMedalsField);
		Checkbox qualifyingTotalRequiredForRankingField = new Checkbox(
		        Translator.translate("Championship.qualifyingTotalRequiredForRanking"),
		        championship.isQualifyingTotalRequiredForRanking());
		medalsLayout.add(qualifyingTotalRequiredForRankingField);

		medalPolicyField.addValueChangeListener(e -> {
			if (!e.isFromClient()) {
				return;
			}
			MedalPolicy medals = e.getValue();
			scoringSystemField.setEnabled(medals == MedalPolicy.TOTAL_ONLY);
			scoringSystemField.setRanking(Ranking.TOTAL);
			scoringSystemItem.setVisible(medals.includesTotal());
			teamPointsPolicyField.setItems(TeamPointsPolicy.allowedFor(medals));
			teamPointsPolicyField.setValue(TeamPointsPolicy.effective(null, medals));
			teamPointsPolicyField.setEnabled(medals != MedalPolicy.TOTAL_ONLY);
		});

		add(medalsLayout);
		add(createSeparator());

		FormLayout scoringLayout = new FormLayout();
		scoringLayout.setResponsiveSteps(new ResponsiveStep("0", 2));

		NativeLabel scoringTitle = new NativeLabel(Translator.translate("Championship.scoringSystemTitle"));
		scoringTitle.getStyle().set("font-weight", "bold");
		scoringLayout.add(scoringTitle);
		scoringLayout.setColspan(scoringTitle, 2);

		ScoringSystemSelect bestAthleteField = createRankingSelect(RankingConfig.getChampionshipBestAthleteRankings(), null);
		bestAthleteField.setRanking(championship.getBestAthleteScoringSystem());
		bestAthleteField.setEnabled(!TcrrCompliance.isEnabled());
		scoringLayout.addFormItem(bestAthleteField, Translator.translate("Championship.bestAthleteScoringSystem"));

		ScoringSystemSelect bestSnatchField = createLiftRankingSelect(
		        championship.getBestSnatchScoringSystem(), Ranking.GAMX_S, Ranking.GAMX_MS);
		scoringLayout.addFormItem(bestSnatchField, Translator.translate("Championship.bestSnatchScoringSystem"));

		ScoringSystemSelect bestCJField = createLiftRankingSelect(
		        championship.getBestCJScoringSystem(), Ranking.GAMX_C, Ranking.GAMX_MC);
		scoringLayout.addFormItem(bestCJField, Translator.translate("Championship.bestCJScoringSystem"));

		add(scoringLayout);
		add(createSeparator());

		FormLayout teamPointsLayout = new FormLayout();
		teamPointsLayout.setResponsiveSteps(new ResponsiveStep("0", 1), new ResponsiveStep("900px", 2));

		NativeLabel teamPointsTitle = new NativeLabel(Translator.translate("Championship.TeamPoints"));
		teamPointsTitle.getStyle().set("font-weight", "bold");
		teamPointsLayout.add(teamPointsTitle);
		teamPointsLayout.setColspan(teamPointsTitle, 2);

		FormLayout.FormItem teamPointsPolicyItem = teamPointsLayout.addFormItem(teamPointsPolicyField,
		        Translator.translate("Championship.TeamPointsPolicy"));
		teamPointsLayout.setColspan(teamPointsPolicyItem, 2);

		IntegerField teamPoints1stField = new IntegerField();
		teamPoints1stField.setValue(championship.getTeamPoints1st() != null ? championship.getTeamPoints1st() : 0);
		teamPointsLayout.addFormItem(teamPoints1stField, Translator.translate("Competition.teamPoints1st"));

		IntegerField teamPoints2ndField = new IntegerField();
		teamPoints2ndField.setValue(championship.getTeamPoints2nd() != null ? championship.getTeamPoints2nd() : 0);
		teamPointsLayout.addFormItem(teamPoints2ndField, Translator.translate("Competition.teamPoints2nd"));

		IntegerField teamPoints3rdField = new IntegerField();
		teamPoints3rdField.setValue(championship.getTeamPoints3rd() != null ? championship.getTeamPoints3rd() : 0);
		teamPointsLayout.addFormItem(teamPoints3rdField, Translator.translate("Competition.teamPoints3rd"));
		boolean tcrrCompliance = TcrrCompliance.isEnabled();
		teamPoints1stField.setEnabled(!tcrrCompliance);
		teamPoints2ndField.setEnabled(!tcrrCompliance);
		teamPoints3rdField.setEnabled(!tcrrCompliance);

		add(teamPointsLayout);
		add(createSeparator());

		FormLayout teamLayout = new FormLayout();
		teamLayout.setResponsiveSteps(new ResponsiveStep("0", 2));

		NativeLabel teamTitle = new NativeLabel(Translator.translate("Championship.MenWomenTeams"));
		teamTitle.getStyle().set("font-weight", "bold");
		Checkbox menWomenTeamsEnabledField = new Checkbox();
		menWomenTeamsEnabledField.setValue(championship.isGenderedTeamsEnabled());
		HorizontalLayout teamHeader = new HorizontalLayout(menWomenTeamsEnabledField, teamTitle);
		teamHeader.setAlignItems(Alignment.CENTER);
		teamHeader.setSpacing(true);
		teamLayout.add(teamHeader);
		teamLayout.setColspan(teamHeader, 2);

		RadioButtonGroup<String> teamMethodField = new RadioButtonGroup<>();
		teamMethodField.setItems(teamMethodItems);
		teamMethodField.setItemLabelGenerator(Translator::translate);
		teamMethodField.setWidthFull();
		String teamMethodInitial = championship.getTeamScoringSystem() != null ? SUM_OF_SCORES : SUM_OF_POINTS;
		teamMethodField.setValue(teamMethodInitial);
		teamMethodField.setEnabled(championship.isGenderedTeamsEnabled());
		teamLayout.addFormItem(teamMethodField, Translator.translate("Championship.teamRankingMethod"));

		ScoringSystemSelect teamScoringSystemField = createRankingSelect(RankingConfig.getScoringRankingsInDisplayOrder(), null);
		teamScoringSystemField.setRanking(championship.getTeamScoringSystem());
		Checkbox teamScoresWithoutTotalField = new Checkbox(
		        Translator.translate("Championship.teamScoresWithoutTotal"),
		        championship.isTeamScoresWithoutTotal());
		Consumer<Boolean> enableTeamScoring = enabled -> {
			teamScoringSystemField.setEnabled(enabled);
			teamScoresWithoutTotalField.setEnabled(enabled);
		};
		enableTeamScoring.accept(championship.isGenderedTeamsEnabled() && SUM_OF_SCORES.equals(teamMethodInitial));
		teamLayout.addFormItem(scoringWithOption(teamScoringSystemField, teamScoresWithoutTotalField),
		        Translator.translate("Championship.teamScoringSystem"));

		teamMethodField.addValueChangeListener(e -> {
			if (!e.isFromClient()) {
				return;
			}
			boolean teamEnabled = Boolean.TRUE.equals(menWomenTeamsEnabledField.getValue());
			boolean isScores = SUM_OF_SCORES.equals(e.getValue());
			enableTeamScoring.accept(teamEnabled && isScores);
			if (isScores && teamScoringSystemField.getRanking() == null) {
				teamScoringSystemField.setRanking(Ranking.GAMX);
			} else if (!isScores) {
				teamScoringSystemField.clear();
			}
		});

		IntegerField maxTeamSizeField = new IntegerField();
		maxTeamSizeField.setValue(championship.getMaxTeamSize());
		teamLayout.addFormItem(maxTeamSizeField, Translator.translate("Competition.AthletesPerTeam"));

		IntegerField maxPerCategoryField = new IntegerField();
		maxPerCategoryField.setValue(championship.getMaxPerCategory());
		teamLayout.addFormItem(maxPerCategoryField, Translator.translate("Competition.maxAthletesPerCategory"));

		IntegerField mensBestNField = new IntegerField();
		mensBestNField.setValue(zeroAsEmpty(championship.getMensBestN()));
		teamLayout.addFormItem(mensBestNField,
		        labelWithHelp("Championship.mixedMensBestN", "Championship.BestNHelp"));

		IntegerField womensBestNField = new IntegerField();
		womensBestNField.setValue(zeroAsEmpty(championship.getWomensBestN()));
		teamLayout.addFormItem(womensBestNField,
		        labelWithHelp("Championship.mixedWomensBestN", "Championship.BestNHelp"));

		add(teamLayout);
		add(createSeparator());

		FormLayout mixedLayout = new FormLayout();
		mixedLayout.setResponsiveSteps(new ResponsiveStep("0", 2));

		Checkbox mixedTeamEnabledField = new Checkbox();
		mixedTeamEnabledField.setValue(championship.isMixedTeamEnabled());
		NativeLabel mixedTitle = new NativeLabel(Translator.translate("Championship.MixedTeam"));
		mixedTitle.getStyle().set("font-weight", "bold");
		HorizontalLayout mixedHeader = new HorizontalLayout(mixedTeamEnabledField, mixedTitle);
		mixedHeader.setAlignItems(Alignment.CENTER);
		mixedHeader.setSpacing(true);
		mixedLayout.add(mixedHeader);
		mixedLayout.setColspan(mixedHeader, 2);

		IntegerField explicitTeamSizeField = new IntegerField();
		explicitTeamSizeField.setValue(championship.getExplicitTeamSize());

		RadioButtonGroup<String> mixedMethodField = new RadioButtonGroup<>();
		mixedMethodField.setItems(teamMethodItems);
		mixedMethodField.setItemLabelGenerator(Translator::translate);
		mixedMethodField.setWidthFull();
		String mixedMethodInitial = championship.getMixedTeamScoringSystem() != null ? SUM_OF_SCORES : SUM_OF_POINTS;
		mixedMethodField.setValue(mixedMethodInitial);
		mixedMethodField.setEnabled(championship.isMixedTeamEnabled());
		mixedLayout.addFormItem(mixedMethodField, Translator.translate("Championship.teamRankingMethod"));

		ScoringSystemSelect mixedTeamScoringSystemField = createRankingSelect(RankingConfig.getScoringRankingsInDisplayOrder(), null);
		mixedTeamScoringSystemField.setRanking(championship.getMixedTeamScoringSystem());
		Checkbox mixedTeamScoresWithoutTotalField = new Checkbox(
		        Translator.translate("Championship.teamScoresWithoutTotal"),
		        championship.isMixedTeamScoresWithoutTotal());
		Consumer<Boolean> enableMixedTeamScoring = enabled -> {
			mixedTeamScoringSystemField.setEnabled(enabled);
			mixedTeamScoresWithoutTotalField.setEnabled(enabled);
		};
		enableMixedTeamScoring.accept(championship.isMixedTeamEnabled() && SUM_OF_SCORES.equals(mixedMethodInitial));
		mixedLayout.addFormItem(scoringWithOption(mixedTeamScoringSystemField, mixedTeamScoresWithoutTotalField),
		        Translator.translate("Championship.teamScoringSystem"));

		RadioButtonGroup<String> mixedSelectionField = new RadioButtonGroup<>();
		mixedSelectionField.setItems(List.of(
		        MIXED_SELECTION_COMBINED,
		        MIXED_SELECTION_EXPLICIT,
		        MIXED_SELECTION_OVERALL,
		        MIXED_SELECTION_PER_GENDER));
		mixedSelectionField.setItemLabelGenerator(this::translateMixedSelectionMode);
		mixedSelectionField.setWidthFull();
		mixedSelectionField.setValue(determineMixedSelectionMode(championship));
		mixedSelectionField.setEnabled(championship.isMixedTeamEnabled());
		mixedLayout.add(mixedSelectionField);
		mixedLayout.setColspan(mixedSelectionField, 2);

		mixedMethodField.addValueChangeListener(e -> {
			if (!e.isFromClient()) {
				return;
			}
			boolean isScores = SUM_OF_SCORES.equals(e.getValue());
			enableMixedTeamScoring.accept(isScores);
			if (isScores && mixedTeamScoringSystemField.getRanking() == null) {
				mixedTeamScoringSystemField.setRanking(Ranking.GAMX);
			} else if (!isScores) {
				mixedTeamScoringSystemField.clear();
			}
		});

		var explicitTeamSizeItem = mixedLayout.addFormItem(explicitTeamSizeField,
		        Translator.translate("Championship.explicitTeamSize"));
		mixedLayout.setColspan(explicitTeamSizeItem, 2);

		IntegerField mixedBestNField = new IntegerField();
		mixedBestNField.setValue(zeroAsEmpty(championship.getMixedBestN()));
		var mixedBestNItem = mixedLayout.addFormItem(mixedBestNField,
		        labelWithHelp("Championship.mixedBestN", "Championship.BestNHelp"));
		mixedLayout.setColspan(mixedBestNItem, 2);

		IntegerField mixedMensBestNField = new IntegerField();
		mixedMensBestNField.setValue(zeroAsEmpty(championship.getMixedMensBestN()));
		var mixedMensBestNItem = mixedLayout.addFormItem(mixedMensBestNField,
		        labelWithHelp("Championship.mixedMensBestN", "Championship.BestNHelp"));

		IntegerField mixedWomensBestNField = new IntegerField();
		mixedWomensBestNField.setValue(zeroAsEmpty(championship.getMixedWomensBestN()));
		var mixedWomensBestNItem = mixedLayout.addFormItem(mixedWomensBestNField,
		        labelWithHelp("Championship.mixedWomensBestN", "Championship.BestNHelp"));

		Runnable refreshMixedSelectionFieldState = () -> {
			boolean mixedEnabled = Boolean.TRUE.equals(mixedTeamEnabledField.getValue());
			boolean enableSelectedMode = mixedEnabled;
			String mixedSelectionMode = mixedSelectionField.getValue();
			boolean explicitSelection = MIXED_SELECTION_EXPLICIT.equals(mixedSelectionMode);
			boolean overallSelection = MIXED_SELECTION_OVERALL.equals(mixedSelectionMode);
			boolean perGenderSelection = MIXED_SELECTION_PER_GENDER.equals(mixedSelectionMode);

			mixedSelectionField.setVisible(mixedEnabled);
			mixedSelectionField.setEnabled(enableSelectedMode);

			explicitTeamSizeItem.setVisible(mixedEnabled && explicitSelection);
			explicitTeamSizeField.setEnabled(enableSelectedMode && explicitSelection);

			mixedBestNItem.setVisible(mixedEnabled && overallSelection);
			mixedBestNField.setEnabled(enableSelectedMode && overallSelection);

			mixedMensBestNItem.setVisible(mixedEnabled && perGenderSelection);
			mixedMensBestNField.setEnabled(enableSelectedMode && perGenderSelection);

			mixedWomensBestNItem.setVisible(mixedEnabled && perGenderSelection);
			mixedWomensBestNField.setEnabled(enableSelectedMode && perGenderSelection);
		};

		mixedSelectionField.addValueChangeListener(e -> {
			if (!e.isFromClient()) {
				return;
			}
			refreshMixedSelectionFieldState.run();
		});

		Runnable refreshFieldState = () -> {
			medalPolicyField.setEnabled(true);
			boolean qualificationPoliciesLocked = FeatureSwitch.USAW_SESSION_BLOCKS.isEffective()
			        || Competition.getCurrent().isEffectiveImwa();
			qualifyingTotalRequiredForMedalsField.setEnabled(!qualificationPoliciesLocked);
			qualifyingTotalRequiredForRankingField.setEnabled(!qualificationPoliciesLocked);
			scoringSystemField.setEnabled(championship.getMedalPolicy() == MedalPolicy.TOTAL_ONLY);
			teamPointsPolicyField.setEnabled(championship.getMedalPolicy() != MedalPolicy.TOTAL_ONLY);
			boolean genderedEnabled = Boolean.TRUE.equals(menWomenTeamsEnabledField.getValue());
			teamMethodField.setEnabled(genderedEnabled);
			enableTeamScoring.accept(genderedEnabled && SUM_OF_SCORES.equals(teamMethodField.getValue()));
			boolean mixedEnabled = Boolean.TRUE.equals(mixedTeamEnabledField.getValue());
			mixedMethodField.setEnabled(mixedEnabled);
			enableMixedTeamScoring.accept(mixedEnabled && SUM_OF_SCORES.equals(mixedMethodField.getValue()));
			refreshMixedSelectionFieldState.run();
		};

		mixedTeamEnabledField.addValueChangeListener(e -> {
			if (!e.isFromClient()) {
				return;
			}
			boolean enabled = Boolean.TRUE.equals(e.getValue());
			mixedMethodField.setEnabled(enabled);
			enableMixedTeamScoring.accept(enabled && SUM_OF_SCORES.equals(mixedMethodField.getValue()));
			refreshMixedSelectionFieldState.run();
		});

		menWomenTeamsEnabledField.addValueChangeListener(e -> {
			if (!e.isFromClient()) {
				return;
			}
			boolean enabled = Boolean.TRUE.equals(e.getValue());
			teamMethodField.setEnabled(enabled);
			enableTeamScoring.accept(enabled && SUM_OF_SCORES.equals(teamMethodField.getValue()));
		});

		refreshFieldState.run();
		add(mixedLayout);

		this.validateHandler = () -> {
			String updatedName = nameField.getValue() != null ? nameField.getValue().trim() : "";
			String mixedSelectionMode = mixedSelectionField.getValue();
			boolean mixedEnabled = Boolean.TRUE.equals(mixedTeamEnabledField.getValue());
			boolean valid = validateChampionshipName(nameField, updatedName, templateMode);
			if (mixedEnabled && MIXED_SELECTION_EXPLICIT.equals(mixedSelectionMode)
			        && (explicitTeamSizeField.getValue() == null || explicitTeamSizeField.getValue() <= 0)) {
				explicitTeamSizeField.setInvalid(true);
				explicitTeamSizeField.setErrorMessage(Translator.translate("ThisFieldIsRequired"));
				valid = false;
			} else {
				explicitTeamSizeField.setInvalid(false);
			}
			if (mixedEnabled && MIXED_SELECTION_OVERALL.equals(mixedSelectionMode)
			        && (mixedBestNField.getValue() == null || mixedBestNField.getValue() <= 0)) {
				mixedBestNField.setInvalid(true);
				mixedBestNField.setErrorMessage(Translator.translate("ThisFieldIsRequired"));
				valid = false;
			} else {
				mixedBestNField.setInvalid(false);
			}
			return valid;
		};

		this.writeHandler = () -> {
			String updatedName = nameField.getValue() != null ? nameField.getValue().trim() : "";
			String mixedSelectionMode = mixedSelectionField.getValue();
			championship.setType(templateMode ? ChampionshipType.U : typeField.getValue());
			championship.setScoringSystem(medalScoringForStorage(scoringSystemField.getRanking()));
			if (!TcrrCompliance.isEnabled()) {
				championship.setBestAthleteScoringSystem(bestAthleteField.getRanking());
				championship.setTeamPoints1st(teamPoints1stField.getValue());
				championship.setTeamPoints2nd(teamPoints2ndField.getValue());
				championship.setTeamPoints3rd(teamPoints3rdField.getValue());
			}
			championship.setBestSnatchScoringSystem(bestSnatchField.getRanking());
			championship.setBestCJScoringSystem(bestCJField.getRanking());
			championship.setMedalPolicy(medalPolicyField.getValue());
			if (!FeatureSwitch.USAW_SESSION_BLOCKS.isEffective()
			        && !Competition.getCurrent().isEffectiveImwa()) {
				championship.setQualifyingTotalRequiredForMedals(
				        Boolean.TRUE.equals(qualifyingTotalRequiredForMedalsField.getValue()));
				championship.setQualifyingTotalRequiredForRanking(
				        Boolean.TRUE.equals(qualifyingTotalRequiredForRankingField.getValue()));
			}
			championship.setTeamPointsPolicy(teamPointsPolicyField.getValue());
			championship.normalizeTeamPointsPolicy();
			boolean genderedEnabled = Boolean.TRUE.equals(menWomenTeamsEnabledField.getValue());
			championship.setGenderedTeamsEnabled(genderedEnabled);
			championship.setTeamScoringSystem(
			        genderedEnabled && SUM_OF_SCORES.equals(teamMethodField.getValue()) ? teamScoringSystemField.getRanking() : null);
			championship.setTeamScoresWithoutTotal(Boolean.TRUE.equals(teamScoresWithoutTotalField.getValue()));
			championship.setMensBestN(mensBestNField.getValue());
			championship.setWomensBestN(womensBestNField.getValue());
			championship.setExplicitMixedTeamMembers(MIXED_SELECTION_EXPLICIT.equals(mixedSelectionMode));
			boolean mixedEnabled = Boolean.TRUE.equals(mixedTeamEnabledField.getValue());
			championship.setMixedTeamEnabled(mixedEnabled);
			championship.setExplicitTeamSize(explicitTeamSizeField.getValue());
			championship.setMixedTeamScoringSystem(
			        mixedEnabled && SUM_OF_SCORES.equals(mixedMethodField.getValue()) ? mixedTeamScoringSystemField.getRanking() : null);
			championship.setMixedTeamScoresWithoutTotal(
			        Boolean.TRUE.equals(mixedTeamScoresWithoutTotalField.getValue()));
			championship.setMixedBestN(MIXED_SELECTION_OVERALL.equals(mixedSelectionMode)
			        ? mixedBestNField.getValue() : null);
			boolean combinedSelection = MIXED_SELECTION_COMBINED.equals(mixedSelectionMode);
			boolean perGenderSelection = MIXED_SELECTION_PER_GENDER.equals(mixedSelectionMode);
			championship.setMixedMensBestN(Championship.resolveMixedGenderLimit(
			        combinedSelection, perGenderSelection, mixedMensBestNField.getValue()));
			championship.setMixedWomensBestN(Championship.resolveMixedGenderLimit(
			        combinedSelection, perGenderSelection, mixedWomensBestNField.getValue()));
			championship.setMaxTeamSize(maxTeamSizeField.getValue());
			championship.setMaxPerCategory(maxPerCategoryField.getValue());
			if (!templateMode && !updatedName.equals(championship.getName())) {
				championship.rename(updatedName, AuditOrigin.fromUi("championship details"));
			}
		};

		validateChampionshipName(nameField, nameField.getValue() != null ? nameField.getValue().trim() : "", templateMode);
	}

	private boolean validateChampionshipName(TextField nameField, String updatedName, boolean templateMode) {
		String canonicalUpdatedName = Championship.canonicalizeChampionshipName(updatedName);
		if (updatedName.isBlank()) {
			nameField.setInvalid(true);
			nameField.setErrorMessage(Translator.translate("ThisFieldIsRequired"));
			nameField.setAutofocus(true);
			nameField.focus();
			return false;
		}
		if (templateMode) {
			nameField.setInvalid(false);
			return true;
		}
		Championship duplicate = findStoredDuplicate(canonicalUpdatedName);
		if (duplicate != null) {
			logger.warn("Rejected championship rename from '{}' to '{}': duplicate championship '{}' already exists",
			        this.championship.getName(), canonicalUpdatedName, duplicate.getName());
			nameField.setInvalid(true);
			nameField.setErrorMessage(Translator.translate("Championship.NameAlreadyExists", canonicalUpdatedName));
			return false;
		}
		if (this.championship.getId() == null && implicitChampionshipNameExists(canonicalUpdatedName)) {
			logger.warn("Rejected new championship '{}': implicit championship from age groups already exists",
			        canonicalUpdatedName);
			nameField.setInvalid(true);
			nameField.setErrorMessage(Translator.translate("Championship.NameAlreadyExists", canonicalUpdatedName));
			return false;
		}
		nameField.setInvalid(false);
		return true;
	}

	private Championship findStoredDuplicate(String canonicalName) {
		for (Championship existing : Championship.findAllIncludingTemplate()) {
			if (sameChampionship(existing)) {
				continue;
			}
			if (sameName(existing.getName(), canonicalName)) {
				return existing;
			}
		}
		return null;
	}

	private boolean sameChampionship(Championship existing) {
		Long editedId = this.championship.getId();
		Long existingId = existing.getId();
		return editedId != null && existingId != null && editedId.equals(existingId);
	}

	private boolean implicitChampionshipNameExists(String canonicalName) {
		for (AgeGroup ageGroup : AgeGroupRepository.findAll()) {
			String implicitName = Championship.canonicalizeChampionshipName(ageGroup.computeChampionshipName());
			if (sameName(implicitName, canonicalName)) {
				return true;
			}
		}
		return false;
	}

	private boolean sameName(String first, String second) {
		return first != null && second != null && first.trim().equalsIgnoreCase(second.trim());
	}

	public boolean validateForm() {
		return this.validateHandler.get();
	}

	public boolean save() {
		if (!validateForm()) {
			return false;
		}
		this.writeHandler.run();
		Championship.update(this.championship);
		ChampionshipRepository.normalizeCompetitionDefaultFlags();
		Championship.reset();
		RankingConfig.updateMustCompute();
		return true;
	}

	private Hr createSeparator() {
		Hr hr = new Hr();
		hr.getStyle().set("margin-top", "0.5em");
		hr.getStyle().set("margin-bottom", "1.0em");
		return hr;
	}

	private Integer zeroAsEmpty(Integer value) {
		return value != null && value == 0 ? null : value;
	}

	private Span labelWithHelp(String labelKey, String helpKey) {
		Icon help = VaadinIcon.QUESTION_CIRCLE_O.create();
		help.getStyle().set("height", "1.2em");
		help.getStyle().set("vertical-align", "top");
		help.getStyle().set("font-weight", "bold");
		help.getStyle().set("cursor", "help");
		help.getElement().setAttribute("aria-label", Translator.translate(helpKey));
		Tooltip.forComponent(help).setText(Translator.translate(helpKey));

		NativeLabel label = new NativeLabel(Translator.translate(labelKey) + " ");
		Span span = new Span();
		span.add(label, help);
		return span;
	}

	private ScoringSystemSelect createRankingSelect(List<Ranking> rankings, String emptyCaption) {
		ScoringSystemSelect select = new ScoringSystemSelect(rankings, emptyCaption);
		select.setWidth("20em");
		select.setOverlayWidth("30em");
		return select;
	}

	private ScoringSystemSelect createLiftRankingSelect(Ranking selected, Ranking senior, Ranking masters) {
		// the "none" translation is lowercase
		String none = StringUtils.capitalize(Translator.translate("none"));
		ScoringSystemSelect select = createRankingSelect(List.of(senior, masters), none);
		select.setRanking(selected);
		return select;
	}

	private VerticalLayout scoringWithOption(ScoringSystemSelect scoringSelect, Checkbox option) {
		VerticalLayout layout = new VerticalLayout(scoringSelect, option);
		layout.setPadding(false);
		layout.setSpacing(false);
		return layout;
	}

	private ScoringSystemSelect createMedalScoringSelect() {
		List<Ranking> items = new ArrayList<>();
		items.add(Ranking.TOTAL);
		items.addAll(RankingConfig.getScoringRankingsInDisplayOrder());
		return createRankingSelect(items, null);
	}

	private Ranking medalScoringForDisplay(Ranking scoringSystem) {
		return scoringSystem != null ? scoringSystem : Ranking.TOTAL;
	}

	private Ranking medalScoringForStorage(Ranking scoringSystem) {
		return scoringSystem != null ? scoringSystem : Ranking.TOTAL;
	}

	private String determineMixedSelectionMode(Championship championship) {
		if (championship != null && championship.isExplicitMixedTeamMembers()) {
			return MIXED_SELECTION_EXPLICIT;
		}
		if (championship == null || championship.isCombinedMenWomenTeams()) {
			return MIXED_SELECTION_COMBINED;
		}
		return championship != null && championship.getMixedBestN() != null && championship.getMixedBestN() > 0
		        ? MIXED_SELECTION_OVERALL
		        : MIXED_SELECTION_PER_GENDER;
	}

	private String translateMixedSelectionMode(String mode) {
		switch (mode) {
			case MIXED_SELECTION_COMBINED:
				return Translator.translate("Championship.combinedMenWomenTeams");
			case MIXED_SELECTION_EXPLICIT:
				return Translator.translate("Championship.explicitMixedTeamMembers");
			case MIXED_SELECTION_OVERALL:
				return Translator.translate("Championship.mixedBestN");
			case MIXED_SELECTION_PER_GENDER:
				return Translator.translate("Championship.mixedMensBestN") + " + "
				        + Translator.translate("Championship.mixedWomensBestN");
			default:
				return mode;
		}
	}
}