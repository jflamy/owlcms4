<!-- markdownlint-disable -->

⚠️⚠️⚠️
**To install and run OWLCMS, you need to use the OWLCMS Control Panel.** This location contains the release notes and the software modules that the control panel will install for you.

- **The OWLCMS Control Panel can be downloaded at [this location](https://github.com/owlcms/controlpanel/releases) and you can refer to the [Installation Instructions](https://jflamy.github.io/owlcms4/#/010-RunningLocally/020-LocalDownloads).**

- **User Documentation for the Control Panel is located at [this location](https://jflamy.github.io/owlcms4/#/010-RunningLocally/010-LocalControlPanel).**

<br>

<!-- 70.0 -->

**New in Release 70.0**

- 70.0.0: **Control Panel version 4.0 or later is required to use the built-in tracker.** Earlier versions start OWLCMS without it.

- 70.0.0: OWLCMS now includes a tracker, which provides additional scoreboards and displays. The control panel starts and stops it with OWLCMS; there is nothing else to install.
  - It can be turned off for computers that cannot run both, with the **Run the built-in tracker if present** option in the control panel.
  - Separate or remote trackers can still be used, at the same time as the built-in one.
  - You can add your own displays and documents with the help of an AI agent; see the [Tracker documentation](https://owlcms.github.io/tracker/).

- 70.0.0: New "Plug-ins" menu entry that opens the home page of the built-in tracker. The entry is only shown when OWLCMS was started with the built-in tracker.

- 70.0.0: Athletes can have a preferred last name and a preferred first name, used instead of the registration name on the scoreboards, the attempt board, the officials' screens, the introduction sheets, and the medal sheets and labels. Start lists, protocols and results keep the registration name.
  - The names can be entered on the registration and weigh-in forms, including while the session is in progress, or in the registration and SBDE spreadsheets.
  - New records keep both names, so that certificates can use the preferred name. The records export and import have an additional `PreferredName` column; files without it can still be imported. The new `preferred_groups` and `preferred_sheets` templates list the records with the preferred names. Recompute the records after changing a name.
  - With Video 3.3.0, the replay screens also show the preferred name. The replay files are still named after the registration name.

- 70.0.0: Speaker notes, for example how to pronounce a name, can be entered for each athlete. They are shown under the name on the announcer's change of athlete notification, which now also appears for the first athlete at the end of the breaks before the snatch and the clean and jerk, and in parentheses after the name on the introduction sheets. They are never shown on the public displays.

- 70.0.0: Loading a local override zip in the Customization tab of the Language and System Settings now shows a dialog with an **Import and Restart** button. OWLCMS stores the zip in the database and restarts to use it. A file that is not a valid zip, or that is empty, is refused, and the zip already stored is kept.

- 70.0.0: With Simple Access, the control panel token can be used to log in from any address, so that a wrong list of authorized addresses for officials can be corrected.

- 70.0.0: With User Accounts, the Jury Chair and the jury members now have separate roles. Only the Jury Chair, the Competition Supervisor and the administrators can open Jury Control.
  - Existing jury accounts keep their password and become Jury Chair accounts. **If the jury members know the password of the `jury` account, change it**, and give the members the new `jurymember` account after setting its password. With several platforms, the names end with the platform, for example `jurymember-A`.
  - The Jury Chair and the jury members each have their own home page. A Chair who votes on a phone logs in there as a jury member.
  - On the mobile pages, accounts no longer see buttons for pages they cannot open.

- 70.0.0: New "Mobile" menu entry, above "Dark Mode", that opens the page for phones and tablets.

- 70.0.0: Technical: updated to Vaadin 25.4.1.

- 70.0.0: Fix: The MQTT user name and password are now correctly checked when they are set with the `OWLCMS_MQTTUSERNAME` and `OWLCMS_MQTTPASSWORD` environment variables.

- 70.0.0: Fix: When `OWLCMS_LOCALDIR` is used, the backup of the local override directory is now available even if there is no `local` folder. The restore is disabled, because it would replace the `local` folder, which is not used in that case.

- 70.0.0: Fix: The attempt board now shows the ceremony under way, for example "Medal Ceremony", when the session is done or when no session is loaded. The name of the session is no longer shown during the ceremonies, because the medals can be those of an earlier session.

- 70.0.0: Fix: The medal ceremony now goes on until it is ended, even if the announcer moves on to the next session or if the countdown runs out in the meantime. It was cut short when the next session was selected in the dialog shown when starting the countdown, and it could not be ended once the countdown to the snatch had run out.

- 70.0.0: Fix: The public multi-ranks and ranking order scoreboards now show the medals during the medal ceremony, like the other public scoreboards.

- 70.0.0: Fix: On the scoreboards, the line with the session and the number of attempts done now shows the clean and jerk as soon as the last snatch has been judged. It was showing the snatch with no attempts done.

- 70.0.0: Fix: On the multi-ranks scoreboards, the second line of the column headers (attempt numbers, age groups) is again above the right columns. It was shifted by one column to the left.

- 70.0.0: Fix: The attempt board no longer announces personal bests as records, with the membership number of the athlete. Personal bests are also ignored in the status used to switch the streaming scenes. The announcer is still notified of them.

For other recent changes, see [the release repository](https://github.com/jflamy/owlcms4/releases)
