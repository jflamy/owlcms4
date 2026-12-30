## Advanced System Settings

These settings are used when running large competitions, or when running in the cloud. To reach them, use `Prepare Competition > Language and System Settings`.

- The [Language and Time Zone](../030-PreCompetitionSetup/030-LanguageAndSystemSettings.md) tab is described with the initial setup.
- Click `Update` at the bottom of the page to save your changes. The zip file buttons in the Customization tab do not need it.
- The passwords are on the Administration page. See [Access Control](./035-AccessControl.md).

### Connections

![Connections tab](img/030-AdvancedSystemSettings/Connections.png)

#### Event Forwarding Connections

OWLCMS sends the competition events to each destination in this list. There can be as many destinations as needed, for example the built-in tracker, a [tracker in the cloud](./170-Tracker.md), and a video application.

The built-in tracker is added automatically by the control panel, and is shown as **Managed by Control Panel**. There is nothing to enter for it.

To add another destination, click `Add destination`, fill in the row, and click `Update`. There is no need to restart OWLCMS.

- **Destination URL**: the start of the address determines the format that is sent.

  | Destination | Address |
  | --- | --- |
  | Tracker in the cloud | `wss://my-comp.fly.dev/ws` |
  | Tracker on another computer | `ws://192.168.1.101:8096/ws`, with the address of that computer |
  | Application that uses the older publicresults format | The `http://` or `https://` address given by that application |

- **Secret update key**: the same key as on the destination. A destination in the cloud should always have one. It can be left empty if the destination does not require a key, for example on a closed local network.
- **Active**: uncheck to stop sending to this destination without losing its address and key.
- **Delete**: removes the destination.

Some rows cannot be edited or deleted, because their address and key are set outside of this page. They can still be made inactive.

- **Managed by Control Panel**: the destination is on this computer, and was set by the control panel.
- **Environment variable**: the destination comes from the [configuration parameters](./140-Configuration.md#remote-public-results-and-video-parameters). This includes a remote tracker entered with `Tracker Connection` in the control panel.

If two rows lead to the same place, only the first one is used. The other one shows **Inactive: resolves to the same address as** the first.

#### Refereeing Device MQTT Server

Refereeing devices connect to the MQTT server that is included in OWLCMS. The default settings work without any change. By default, any device on the network can connect.

- **MQTT User Name** and **MQTT Password**: if a user name is set, the devices must provide it, with the password. Set both: the password is not checked if there is no user name. Setting them is recommended in the cloud, or if the network is shared. If they are also set as [startup parameters](./190-MQTT.md#configuration-using-the-configuration-file-or-environment-variables), the parameters have priority.
- **MQTT Port Number**: 1883 if left empty. Restart OWLCMS after changing it.
- **Enable Built-in MQTT Server**: uncheck if no refereeing devices are used. Restart OWLCMS after changing it.

See [MQTT Server Configuration](./190-MQTT.md) for the details, and for using an external MQTT server.

### Features

This tab turns specialty features on or off. Each one is explained on the page itself. See [Feature Toggles](./150-FeatureToggles.md).

### Customization

![Customization tab](img/030-AdvancedSystemSettings/Customization.png)

#### Selection of the Available Excel Templates

OWLCMS comes with predefined document templates. A federation can edit them, and rename them, for example to translate the names. The modified templates are in the `local/templates` folder.

Check **Show only local templates** to hide the templates provided with OWLCMS, so that only the ones in `local/templates` are listed.

#### Override Resources

The `local` folder contains the files that replace the ones provided with OWLCMS: templates, styles, age groups, flags, etc. In the cloud, there is no permanent folder, so a zip of the `local` folder is stored in the database instead.

Prepare and test the files on a laptop first. When everything is correct, create the zip and load it in the cloud application. See [Packaging Local Settings](./070-UploadingLocalSettings.md) for the steps.

These buttons are for the zip stored in the database:

- **Load a local override zip to the database**: click `Select zip file`, select the zip, and click `Import and Restart`. This stores the zip and restarts OWLCMS to use it. The zip is then used instead of the whole `local` folder. For the files that are not in the zip, the ones provided with OWLCMS are used.
- **Retrieve the override zip from database**: downloads the stored zip, for example to modify it.
- **Clear stored overrides**: `Delete stored zip file` deletes the stored zip, after a confirmation. The `local` folder is used again, if there is one. OWLCMS does not restart, and the translations and scoring coefficients that came from the zip stay in use until the next restart.

These buttons are for the `local` folder of the laptop:

- **Backup the laptop local override directory**: downloads the override files in use as a zip. If a zip is stored in the database, these are the files from that zip, not the ones in the `local` folder. In the cloud, where there is no `local` folder, this is disabled: use **Retrieve the override zip from database**. Before loading this zip in the cloud, we recommend removing the files that you did not change.
- **Restore the laptop local override directory**: replaces the `local` folder with the contents of a zip. This is disabled when the `OWLCMS_LOCALDIR` environment variable designates another folder, because the `local` folder is then not used. See [Local Override Files](./140-Configuration.md#local-override-files).

> **Restore deletes everything in the `local` folder** before unpacking the zip, and does not ask for a confirmation. Make a backup first.

### Visual Styling

The scoreboard styles are now selected on the `Start Displays` page, at the top of the tab where they are used. Select the style and click `Apply`.

![Style selection](img/030-AdvancedSystemSettings/VisualStyling.jpg)

| Tab | Default style |
| --- | --- |
| Warmup Scoreboards | `nogrid` |
| Public Scoreboards | `nogrid` |
| Video Streaming | `transparent` |

The following styles are provided:

- `nogrid`: the usual style for scoreboards.
- `grid`: an older style, where the cells have borders.
- `public`: a fancier display for large venues, without the athlete information at the top.
- `transparent`: like `public`, but without a background, so that the video software can show the camera behind it.

To create your own style, see [Scoreboard Styling](./080-Styles.md). The list also shows the styles found in `local/css`.
