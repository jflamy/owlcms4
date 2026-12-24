<!-- markdownlint-disable -->

⚠️⚠️⚠️
**To install and run OWLCMS, you need to use the OWLCMS Control Panel.** This location contains the release notes and the software modules that the control panel will install for you.

- **The OWLCMS Control Panel can be downloaded at [this location](https://github.com/owlcms/owlcms-controlpanel/releases). and you can refer to the [Installation Instructions](https://jflamy.github.io/owlcms4/#/LocalDownloads.md)**

- **User Documentation for the Control Panel is located at [this location](https://jflamy.github.io/owlcms4/#/LocalControlPanel.md)**

<br>

<!-- 70.0 -->

**New in Release 70.0**

- 70.0.0: **Control Panel version 3.13 or later is required to use the built-in tracker.** Earlier versions start OWLCMS without it.

- 70.0.0: Experimental: OWLCMS now includes a tracker, which provides additional scoreboards and displays. The control panel starts and stops it with OWLCMS; there is nothing else to install.
  - It can be turned off for computers that cannot run both, with the **Run the built-in tracker if present** option in the control panel.
  - Separate or remote trackers can still be used, at the same time as the built-in one.

- 70.0.0: New "Plug-ins" menu entry that opens the home page of the built-in tracker. The entry is only shown when OWLCMS was started with the built-in tracker.

<!-- 69.2 -->

**New in Release 69.2**

- 69.2.0: When starting a session with less than 5 minutes left before the scheduled introduction, the break dialog proposes a countdown duration, rounded up to the minute (00:00 if already late).

- 69.2.0: Jury reviews and decisions are shown on the current athlete video displays (lower thirds), all displays show the corrected attempt as soon as the jury decides.

- 69.2.0: The initial votes, review votes and jury decision are recorded for each lift and included in the database export.

- 69.2.0: The settings for lifting order (women first, round-robin, fixed order), jury size and number of referees can be set in advance for each session.

- 69.2.0: Fix: When a tracker reconnects during a session, OWLCMS now immediately sends the current state of every platform, including the athlete clock if shown. Previously it waited until the next event on each platform.

- 69.2.0: Fix: Provisional records are now rebuilt when a jury reversal, an announcer correction or an athlete card correction changes a good lift. Previously a record could remain for a lift that ended as a no lift. (#1458)

- 69.2.0: Fix: When the announcer reverses a lift, the lift keeps the time of the original decision.

<!-- 69.1 -->

**New in Release 69.1.1**

- 69.1.1: Summoning the referees when there is no deliberation or challenge now starts a "Jury - Referee Discussion" pause instead of a jury deliberation.
  - Resume Competition ends the pause without the "review vote is not finished" warning.
  - Pressing Deliberation or Challenge during the pause starts the review as usual.

- 69.1.1: Fix: On Jury Control, a decision entered by the announcer (flag decision) is shown as a single light with a check mark or X, as on the other pages

- 69.1.1: Fix: On the jury box and Jury Control, Resume Competition again clears the referee and jury lights when no deliberation, challenge or referee discussion is under way.

**New in Release 69.1**

- 69.1.0: Immediate referee decisions now show the down signal for 1 second by default instead of 1.5 seconds. The minimum down-signal duration can be adjusted in `timing.properties`.

- 69.1.0: Result-document rank accessors now show the applicable DNQ, DNF, Guest, or NC status code and hide unfinished category ranks when interim ranks are disabled.

- 69.1.0: Performance: Recompute Ranks now runs asynchronously, was rewritten for better database behaviour, and shows a progress notification while recalculating.

- 69.1.0: Additional athlete-card template variants that show the registration category's qualifying total below the entry total (when one is defined).

- 69.1.0: Added a mobile `/pictures` page for taking or selecting athlete photos and queuing them for upload.
  - The page loads the complete athlete roster, stores queued pictures in browser storage, and supports individual, batch, retry, and clear-all actions.
  - Athlete pictures without a membership use a stable generated identity that is saved with the athlete.

- 69.1.0: At weigh-in, athletes added after the lot draw are given lot numbers for the selected session without changing existing lot numbers.
  - The assignment is randomized, follows the current highest lot number, and is serialized across weigh-in operators.
  - Redrawing all lot numbers now explicitly warns that documents and tie breaks are affected and that start numbers will be cleared.

- 69.1.0: On the Announcer page, the Show Decision Lights and Single Referee options are now independent; toggling one no longer clears the other.

- 69.1.0: The session results and competition results pages have a new "Compute scores for DNF" checkbox next to the Best Athlete scoring system.
  - When unchecked (default) an athlete who finished without a total has a score of 0.
  - When checked, the score is computed from the best snatch and best clean and jerk, as the team scoring does when the same option is set for the championship. This only changes the score shown; the best athlete rank is unchanged.
  - If you produce documents with the checkbox, the value is injected into the documents
  - Select the same scoring system and setting as the team championship (gendered and mixed teams can differ) to show the team scores in the Score column or in your session results documents.

- 69.1.0: Added indication on athlete card of how much the athlete can go down and still meet the 20kg rule.
  - cleaned up error messages for consistency.

- 69.1.0: Score-based scoreboards (Sinclair, Q-points, GAMX and other scores) can show the kg an athlete needs to move up in the score ranking.
  - "Show kg to Lead" shows the kg needed to take the lead; 
  - "Show kg Delta" shows the kg needed to go up by one rank. Both are on by default and can be enabled independently.
  - Available on the scoreboards, medals, rankings and Top Score displays, through the display options, the `showKgLeader` and `showKgDelta` URL parameters, and the matching feature switches.

- 69.1.0: Championships can independently require meeting the category qualifying total for the total medal and for ranking (both enabled by default in the Medals section).
  - Enabling IMWA rules overrides these settings to require the qualifying total for the total medal only, keeping athletes below the qualifying total ranked, and disables editing them while active.
  - Both settings are saved in database exports and age-group workbooks.

- 69.1.0: Athletes can be assigned an extra minute on each clock.
  - The 1:00 and 2:00 clocks become 2:00 and 3:00 on the Announcer and Timekeeper pages, with black-on-yellow warning buttons.
  - Warning and final-warning times, clock displays, forwarded timer data, and audit records follow the allocated clock; a 2:00 clock extended from 1:00 has no initial warning.

- 69.1.0: Cleaned-up tie breaks between athletes of the same category in different sessions
  - Sessions scheduled at different times follow TCRR
  - Sessions scheduled to start at the same time (to the minute) are treated as one platform: lifting-order tie breaks apply, with lot number as the final tie break.
  - Score ties (Sinclair, GAMX, ...) between athletes of different categories now go to the smallest lot number.
  - The `alwaysUseLiftingOrderTieBreaks` feature switch forces lifting-order tie breaks for all sessions; this would only be needed for an IMWA setting where
    the concurrent sessions are not scheduled "to the minute"

- 69.1.0: Athletes can store additional custom JSON data.
  - Editable in a collapsed "Additional JSON Data" section on the registration form's Additional Information tab, with JSON object validation.
  - Preserved across JSON database exports/imports, SBDE and registration spreadsheets, and available to report templates (e.g., `${a.extra.state}`).

- 69.1.0: Improved mobile device page navigation

- 69.1.0: Added a Clear function for category selection on the registration form for meets with large numbers of age groups.

- 69.1.0: Personal Best records can be created and updated from registered athlete data and the best lifts achieved in the current competition.

- 69.1.0: Public and transparent display headers can use a custom `BigTitle` font installed locally.
  - The `scripts/download-big-title-font.sh` script you can get from the source  repository selects the requested Google Font and generates the matching local font stylesheet, including multi-subset fonts.

- 69.1.0: Removed the obsolete `usawCollars` feature switch, which assumed a 10 kg bar.
  - To meet the updated USAW practices, use the standard bar-loading settings instead: enable the `lightBarU13` feature switch, enable the 5 kg bar on the platform, and set the collar threshold to 45 kg.

- 69.1.0: local/robi/RobiCategories.xlsx is now in the OWLCMS records format, extracted from the IWF site.

- 69.1.0: Language and System Settings can reload, download, or remove local translation overrides.
  - The public Google Sheet download is available without a key so translators with access to the sheet can pull it in directly
  - The authoritative development file has a separate API-keyed update action.

- 69.1.0: Usability: Refined the no-grid dark mode scoreboard styles
  - Improved contrast and color separation for current athletes, groups, totals, records, and medal-score columns.
  - Added clearer spacing and tabular-number alignment for medal scores and kg-difference columns.

- 69.1.0: Simulation scheduling now orders each platform's sessions by expected start time, falling back to natural session name order, and clears previous done status and lift timestamps on non-skipped sessions when restarting.

- 69.1.0: Fix: Recompute New Records no longer fails when results were entered manually on the athlete card; such results have no lift time.
  - The lifting order and the time of other lifts is used to determine who owns the records.
  - In some cases, there is not enough information to determine unambiguously, and warnings are given.

- 69.1.0: Fix for Hibernate 5 timezone nonsense affecting local date and time storage
  - Database storage is migrated from SQL-native fields to timezone-independent ISO-8601 text to work around Hibernate and gain full control.
  - Existing databases are migrated automatically at startup.

- 69.1.0: Fix: In System Settings, uploading a local customization ZIP now works even when the `local` directory does not exist yet (for example, on a fresh installation).
  - The ZIP replaces the entire `local` directory: files that are not in the ZIP are removed. The new files are used without restarting.

- 69.1.0: Fix: MQTT client ids longer than 23 character could be generated with long platform names

For other recent changes, see [the release repository](https://github.com/jflamy/owlcms4/releases)
