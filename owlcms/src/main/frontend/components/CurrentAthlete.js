import { html, LitElement, css } from "lit";
import { stylesheetHref } from "./stylesheetHref.js";
/*******************************************************************************
 * Copyright (c) 2009-2023 Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/

class CurrentAthlete extends LitElement {
  static get is() {
    return "currentathlete-template";
  }

  render() {
	const board = this.board;
    return html` 
      <link rel="stylesheet" type="text/css" .href="${stylesheetHref(this, "colors")}"/>
      <link rel="stylesheet" type="text/css" .href="${stylesheetHref(this, "currentathlete")}"/>
     
      <div class="${this.wrapperClasses()}" style="${this.colorOverride}">
        <div class="waiting" style="${this.waitingStyles()}">
          <!-- div class="competitionName">[[competitionName]]</div><br -->
          <div class="nextGroup">${this.t?.WaitingNextGroup}</div>
        </div>

        <div class="attemptBar" style="${this.attemptBarStyles()}">
          <div class="startNumber" style="${this.startNumberStyles()}"><span>${board.startNumber}</span> </div>
          <div class="fullName ellipsis" style="${this.fullNameStyles()}" .innerHTML="${board.fullName}"></div>
          <div class="clubName ellipsis" style="${this.teamNameStyles()}"><div class="clubNameEllipsis">${board.team}</div></div>
          <div class="attempt" style="${this.attemptStyles()}"><span .innerHTML="${board.lift}"></span></div>
          <div class="weight" style="${this.weightStyles()}">
            <span >${board.weight}<span style="font-size: 75%" >&nbsp;${this.t?.KgSymbol}</span></span>
          </div>
          <div class="timer athleteTimer" style="${this.athleteTimerStyles()}">
            <timer-element id="timer"></timer-element>
          </div>
          <div class="timer breakTime" style="${this.breakTimerStyles()}">
            <timer-element id="breakTimer"></timer-element>
          </div>
          <div class="decisionBox" style="${this.decisionStyles()}">
            <!-- down signal: the platform's decision element -->
            <decision-element id="decisions" style="${this.downSignalStyles()}"></decision-element>
            <!-- decision and review: driven by the decision section state machine -->
            <div class="reviewDecisions" style="${this.reviewStyles()}">
              <div class="refLights">
                ${(board.decisions ?? []).map(d => html`<div class="refLight ${d}"></div>`)}
              </div>
              <div class="juryLights jurors${(board.juryDecisions ?? []).length}" style="${(board.juryDecisions ?? []).length ? "" : "display:none"}">
                ${(board.juryDecisions ?? []).map(d => html`<vaadin-icon class="juryLight ${d}" icon="${this.juryIcon(d)}"></vaadin-icon>`)}
              </div>
            </div>
          </div>
          <!-- hidden elements required because we subclass the results page -->
          <div class="notused" style="display:none">
            <timer-element id="decisionSectionTimer"></timer-element>
            <timer-element id="decisionSectionBreakTimer"></timer-element>
            <timer-element id="decisionSectionStopwatch"></timer-element>
            <decision-element id="decisionSectionReferee"></decision-element>
          </div>
          <div class="attempts" style="${this.attemptStyles()}${this.isReviewBarShown() ? "; grid-column: 1/6" : ""}">
            <div class="reviewBar" style="${this.reviewBarStyles()}">
              <span class="reviewStatus" style="${board.juryLabel ? "" : "display:none"}">${board.juryLabel}</span>
              <span class="reviewVerdict ${board.verdict}" style="${board.verdictText ? "" : "display:none"}">${board.verdictText}</span>
              <span class="reviewRule" style="${board.verdictRule ? "" : "display:none"}">${board.verdictRule}</span>
            </div>
            <table class="results" id="resultsDiv" style="${this.isReviewBarShown() ? "display:none" : ""}">
              ${(board.athletes ?? []).map(
                (item) => html`
                  ${!item.isSpacer
                    ? html`
                        <tr>
                          <td class="category">
                            <div>${item.category}</div>
                          </td>
                          <td class="spacer">&nbsp;</td>
                          <td class="liftName">
                            <div .innerHTML="${this.t?.Snatch}"></div>
                          </td>
                          ${(item.sattempts ?? []).map(
                            (attempt) => html`
                              <td class="${(attempt.liftStatus ?? "") + " " + (attempt.className ?? "")}" >
                                <div>${attempt.stringValue}</div>
                              </td>
                            `)}
                          <td class="showRank">
                            <div>
                              ${this.t?.Rank} <b>${item.snatchRank}</b>
                            </div>
                          </td>
                          <td class="spacer">&nbsp;</td>
                          <td class="liftName">
                            <div
                              .innerHTML="${this.t?.Clean_and_Jerk}"
                            ></div>
                          </td>
                          ${(item.cattempts ?? []).map(
                            (attempt) => html`
                              <td class="${(attempt.liftStatus ?? "") + " " + (attempt.className ?? "")}">
                                <div>${attempt.stringValue}</div>
                              </td>
                            `)}
                          <td class="showRank">
                            <div>
                              ${this.t?.Rank} <b>${item.cleanJerkRank}</b>
                            </div>
                          </td>
                          <td class="spacer">&nbsp;</td>
                          <td class="liftName">
                            <div id="totalNameTd" style="${this.decisionHiddenStyles()}" .innerHTML="${this.t?.Total}"></div>
                          </td>
                          <td class="total" style="${this.decisionHiddenStyles()}">
                            <div id="totalCellTd" style="${this.decisionHiddenStyles()}">${item.total}</div>
                          </td>
                          ${this.showMedalScore ? html`
                            <td class="medalScore"><div>${this.medalScoringName}: ${item.medalScore}${item.medalKgTop ? ` (${item.medalKgTop})` : ""}${item.medalKgUp ? ` / ${item.medalKgUp}` : ""}</div></td>
                          ` : html``}
                          <td class="totalRank">
                            <div id="totalRankTd" style="${this.decisionHiddenStyles()}">${this.t?.Rank} <b>${item.medalRank}</b> </div>
                          </td>
                          ${this.showSinclair ? html`<td class="sinclair"><div>${this.scoringName}: ${item.sinclair}</div></td>` : html``}
                          ${this.showSinclairRank ? html`<td class="sinclairRank"><div>${this.t?.Rank} <b>${item.sinclairRank}</b></div></td>` : html``}
                        </tr>
                      `
                    : html``}
                `)}
            </table>
          </div>
        </div>
      </div>`;
  }

  static get properties() {
    return {
      showMedalScore: {type: Boolean},
      medalScoringName: {},
      scoringName: {},
      showSinclair: {type: Boolean},
      showSinclairRank: {type: Boolean},
      boardState: { type: Object, noAccessor: true },
      competitionName: {},
      displayType: {},
      groupName: {},
      groupDescription: {},
      platformName: {},

      // translation map
      t: { type: Object },

      // style sheets & misc.
      javaComponentId: {},
      stylesDir: {},
      autoVersion: {},
    };
  }

  firstUpdated(_changedProperties) {
    console.debug("ready");
    super.firstUpdated(_changedProperties);
  }

  start() {
    this.renderRoot.querySelector("#timer").start();
  }

  wrapperClasses() {
    var classes = "wrapper";
    classes = classes + (this.platformName ? " " + this.platformName : "");
    classes = classes + (this.darkMode ? " " + this.darkMode : "");
    classes = classes + (this.teamWidthClass ? " " + this.teamWidthClass : "");
    classes = classes + ((this.board.mode === "WAIT") ? " bigTitle" : "");
    return classes;
  }

  waitingStyles() { /* originally flex */
    return "display: " + ((this.board.mode === "WAIT")  ? "grid" : "none");
  }

  attemptBarStyles() {
    return "display: " + ((this.board.mode === "WAIT") ? "none" : "grid");
  }

  fullNameStyles() {
    return  "display: " + ((this.board.mode === "WAIT") ? "none" : "grid");
  }

  teamNameStyles() {
    return "display: " + ((this.isBreak()) ? "none" : "grid");
  }

  attemptStyles() {
    return "display: grid; visibility: " + ((this.isBreak() && this.board.mode !== "SESSION_DONE") ? "hidden" : "visible");
  }

  startNumberStyles() {
    return "display: " + (this.isBreak() ? "none" : "grid");
  }

  weightStyles() {
    // weights are visible during lift countdowns
    return "display: " + ((this.board.mode === "LIFT_COUNTDOWN" || this.board.mode === "LIFT_COUNTDOWN_CEREMONY" || (this.board.mode === "CURRENT_ATHLETE")) ? "grid" : "none");
  }

  athleteTimerStyles() {
   return "display: " + (this.isBreak() ? "none" : "grid");
  }

  breakTimerStyles() {
    return "display:" + ((this.board.mode === "INTRO_COUNTDOWN" || this.board.mode === "LIFT_COUNTDOWN" || this.board.mode === "LIFT_COUNTDOWN_CEREMONY") ? "grid" : "none");
  }

  decisionStyles() {
    return "display: " + ((this.board.mode === "CURRENT_ATHLETE" && this.board.showDecisions) ? "grid" : "none");
  }

  downSignalStyles() {
    return "padding:1ex; display: " + (this.board.review ? "none" : "block");
  }

  reviewStyles() {
    return "display: " + (this.board.review ? "grid" : "none");
  }

  // same marks as the jury circles of the decision element
  juryIcon(decision) {
    switch (decision) {
      case "voted":
        return "vaadin:circle";
      case "white":
        return "vaadin:check-circle";
      case "red":
        return "vaadin:close-circle";
      default:
        return "vaadin:circle-thin";
    }
  }

  // during a jury or challenge review the bottom bar shows the status instead of the attempts
  isReviewBarShown() {
    return Boolean(this.board.review && this.board.juryLabel + this.board.verdictText);
  }

  reviewBarStyles() {
    return "display: " + (this.isReviewBarShown() ? "flex" : "none");
  }

  decisionHiddenStyles() {
    return "visibility: " + ((this.board.mode === "CURRENT_ATHLETE" && this.board.showDecisions) ? "hidden" : "");
  }

  isBreak() {
    return this.board.mode === "INTERRUPTION" || this.board.mode === "INTRO_COUNTDOWN" || this.board.mode === "LIFT_COUNTDOWN" || this.board.mode === "CEREMONY" || this.board.mode === "SESSION_DONE"
  }

  isCountdown() {
    return  this.board.mode === "INTRO_COUNTDOWN" || this.board.mode === "LIFT_COUNTDOWN"
  }

  constructor() {
    super();
    this._boardState = CurrentAthlete.emptyBoardState();
  }

  get board() {
    return this._boardState;
  }

  get boardState() {
    return this._boardState;
  }

  set boardState(value) {
    const oldValue = this._boardState;
    if (oldValue && value && Number(value.sequence) < Number(oldValue.sequence)) {
      return;
    }
    this._boardState = value ?? CurrentAthlete.emptyBoardState();
    this.requestUpdate("boardState", oldValue);
  }

  static emptyBoardState() {
    return {
      athletes: [],
      decisions: [],
      fullName: "",
      lift: "",
      juryDecisions: [],
      juryLabel: "",
      mode: "WAIT",
      review: false,
      sequence: 0,
      showDecisions: false,
      startNumber: 0,
      team: "",
      verdict: "",
      verdictRule: "",
      verdictText: "",
      weight: ""
    };
  }

  firstUpdated(_changedProperties) {
    console.debug("ready");
    super.firstUpdated(_changedProperties);
  }

}

customElements.define(CurrentAthlete.is, CurrentAthlete);
