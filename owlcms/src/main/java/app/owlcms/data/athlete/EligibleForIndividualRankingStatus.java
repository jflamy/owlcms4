package app.owlcms.data.athlete;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import app.owlcms.i18n.Translator;

/**
 * Indicates the athlete's participation status.
 *
 * <p>OOC and DSQ values are stored on the athlete. DNF values are computed
 * from the athlete's results for a specific participation and must not be
 * assigned during registration.</p>
 */
public enum EligibleForIndividualRankingStatus {
    OOC_INVITED(ParticipationStatus.OOC, "Results.Guest"),
    OOC_DID_NOT_MAKE_WEIGHT(ParticipationStatus.OOC, "Results.Extra"),
    OOC_OUT_OF_AGE_RANGE(ParticipationStatus.OOC, "Results.Extra"),
    /**
     * Pre-competition qualification problem. The athlete is allowed to
     * participate but is not ranked.
     */
    OOC_QUALIFICATION(ParticipationStatus.OOC, "Results.Extra"),
    OOC_ADMINISTRATIVE(ParticipationStatus.OOC, "Results.Extra"),
    DSQ_DOPING(ParticipationStatus.DSQ, "Results.DSQ"),
    DSQ_DISCIPLINARY(ParticipationStatus.DSQ, "Results.DSQ"),
    DSQ_20KG(ParticipationStatus.DSQ, "Results.DSQ"),
    OOC_OTHER(ParticipationStatus.OOC, "Results.Extra"),
    DNF_NO_TOTAL(ParticipationStatus.DNF, "Results.DNF"),
    DNF_INSUFFICIENT_TOTAL(ParticipationStatus.DNF, "Results.DNQ"),
    ELIGIBLE(ParticipationStatus.INCLUSION, null);

    public enum ParticipationStatus {
        OOC, // Out Of Competition / out-of-classification reasons
        DNF, // Eligible athlete who lost a total ranking during or after lifting
        DSQ, // Disqualification reasons
        INCLUSION // Explicit inclusion reasons (e.g., ELIGIBLE)
    }

    private final ParticipationStatus type;
    private final String codeKey;

    EligibleForIndividualRankingStatus(ParticipationStatus type, String codeKey) {
        this.type = type;
        this.codeKey = codeKey;
    }

    public ParticipationStatus getType() {
        return type;
    }

    public boolean isDisqualification() {
        return type == ParticipationStatus.DSQ;
    }

    public boolean isOutOfCompetition() {
        return type == ParticipationStatus.OOC;
    }

    public boolean isRestrictedParticipation() {
        return isOutOfCompetition();
    }

    public boolean isInsufficientTotal() {
        return type == ParticipationStatus.DNF;
    }

    public boolean isInclusion() {
        return type == ParticipationStatus.INCLUSION;
    }

    public boolean isSelectable() {
        return !isInsufficientTotal();
    }

    public String getCode() {
        return getCode(Translator.getLocale());
    }

    public String getCode(Locale locale) {
        if (this.codeKey == null) {
            return "";
        }
        String translated = Translator.translateOrElseNull(this.codeKey, locale);
        return translated == null ? "" : translated;
    }

    public static List<EligibleForIndividualRankingStatus> selectableValues() {
        return Arrays.stream(values()).filter(EligibleForIndividualRankingStatus::isSelectable).toList();
    }

    @Override
    public String toString() {
        return name();
    }
}
