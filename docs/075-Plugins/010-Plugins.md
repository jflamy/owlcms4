OWLCMS comes with plug-ins, which are used to prepare and run a competition. They produce documents such as accreditation badges and medal counts, and video overlays. They are also another way to do the scoreboards: you can use theirs, the [scoreboards of OWLCMS](../070-ScoreboardsAndResults/010-Displays.md), or both. The plug-ins are provided by the **Tracker** module. Tracker is included in OWLCMS 70 and later, and starts and stops with it.

Tracker receives the competition from OWLCMS as it happens. The plug-ins only show the competition: they never change it, and the competition continues if Tracker stops.

> The plug-ins need the [Control Panel](../010-RunningLocally/010-LocalControlPanel.md), version 4.0 or later. Earlier versions start OWLCMS without the plug-ins.

## Opening the Plug-ins

Start OWLCMS from the control panel, then click **Plug-ins** in the OWLCMS menu. The plug-ins page opens in a new tab, in the language of the OWLCMS page.

![The plug-ins page](img/010-Plugins/PluginsPage.png)

**Connected**, at the top, means that the plug-ins receive the competition from OWLCMS. The list next to it changes the language.

Each plug-in has a card. The cards are grouped in sections; click a section to open it. The section that is open moves to the top.

| Section | Plug-ins |
| --- | --- |
| Documents | [Medal Count](./020-Examples.md#medal-count), [Credentials](../100-AdvancedTopics/120-Credentials.md), Referee Assignments |
| Video | Celebrations: a video shown for good lifts, no lifts and new records |
| Jury | Replays: see [Jury Replays](../060-Refereeing/030-JuryReplays.md) |
| Team Scoreboards | Team Scoreboard, with the current and predicted scores of each team, and [Team Rankings](./020-Examples.md#team-rankings) |
| Standard Scoreboards | Standard Scoreboard, Lifting Order, Rankings |
| Attempt Information | Attempt Board, Attempt Bar, [Lower Third](./020-Examples.md#lower-third) |
| Checkpoints | Checkpoints: copies the competition and its logs to a folder at regular intervals |

## Using a Card

- The scoreboards have one button for each platform. The other cards have a single **Open** or **Generate** button. The page opens in a new tab.
- The other computers of the competition can show the same page: copy its address, using the address of the OWLCMS computer instead of `localhost`. The plug-ins use port 8096. For example, if OWLCMS is at `http://192.168.1.100:8080`, the plug-ins are at `http://192.168.1.100:8096`.
- **Settings** opens the options of the plug-in, such as the language or the columns to show. **Open** shows the page with what is on the screen, to try it. **Save as Defaults** keeps the values for the next times.

> The plug-ins page has no sign-in. Anyone who can reach the computer on the network can open the plug-ins and change their settings.

The [example plug-ins](./020-Examples.md) show three of them in detail.

## If the Plug-ins Menu Entry Is Missing

The entry is only shown when OWLCMS was started with its built-in Tracker.

- An OWLCMS that runs in the cloud does not include a tracker. Connect it to a [remote tracker](../100-AdvancedTopics/170-Tracker.md) instead.
- Check that the control panel is version 4.0 or later.
- In the control panel, click `Options` next to the OWLCMS version, then `Tracker Connection`. **Run the built-in tracker** must be checked. It can be unchecked for a computer that is not powerful enough to run both.
- If OWLCMS uses accounts, your account must be allowed to open the displays.
- If the control panel says that the built-in tracker did not start, the message gives the reason, such as another program that uses port 8096.

Restart OWLCMS after a change.

## Files and Updates

What you add and save is in the `tracker` folder of the OWLCMS version. To see it, use the `Files` button next to the version in the control panel.

| Folder | Contents |
| --- | --- |
| `tracker/settings` | The settings that you saved and the files that you uploaded |
| `tracker/plugins` | The plug-ins that you added |

When you update OWLCMS, the control panel copies both to the new version. If the new version has a different copy of one of your plug-ins, it asks which one to keep.

## Going Further

- [Credentials](../100-AdvancedTopics/120-Credentials.md) is a more advanced plug-in, with templates that you can change and separate settings for each competition.
- You can make your own scoreboards, overlays and documents, without programming, by asking an AI agent. See the [Tracker documentation](https://owlcms.github.io/tracker/).
- To show scoreboards to the public on the Internet, see [Web Scoreboards](../070-ScoreboardsAndResults/030-TrackerScoreboards.md).
- To run Tracker on another computer or in the cloud, see [Remote Trackers](../100-AdvancedTopics/170-Tracker.md).
