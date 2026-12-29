## Remote Trackers

The [plug-ins](../095-Plugins/010-Plugins.md) are provided by the Tracker module, which is included in OWLCMS and runs on the same computer. This is enough for most competitions. Tracker can also run separately, for example

- in the cloud, so that anyone with an Internet connection can watch the scoreboards;
- on another computer of the competition network, if the OWLCMS computer is not powerful enough to run both.

OWLCMS sends the competition to a remote tracker in addition to the built-in one. Both can be used at the same time.

### Tracker in the Cloud

The [Web Scoreboards](../070-ScoreboardsAndResults/030-TrackerScoreboards.md) page explains how to create the cloud application, how to connect OWLCMS to it, and how to give direct links to the public.

### Tracker on Another Computer

On the other computer:

1. Install the [Control Panel](../010-RunningLocally/020-LocalDownloads.md).
2. If there is no `Tracker` tab, select it in the `Modules` menu.
3. Install a version of Tracker, and click `Launch`.

Then connect OWLCMS to that computer, as explained in the next section.

### Connecting OWLCMS to a Remote Tracker

In the control panel of the OWLCMS computer:

1. Click `Options` next to the OWLCMS version, then `Tracker Connection`.
2. Check **Enable Tracker connection**.
3. Enter the address of the tracker, and its shared key if it has one. A tracker in the cloud should always have one.
4. Save, and restart OWLCMS.

| Where Tracker runs | Address |
| --- | --- |
| In the cloud | `wss://my-comp.fly.dev/ws` |
| Another computer | `ws://192.168.1.101:8096/ws`, with the address of that computer |

To use the same connection for all the OWLCMS versions that you install later, use `Default Tracker Connection` in the `Options` menu at the top of the OWLCMS tab.

If OWLCMS was not started by the control panel, for example in the cloud, the address and the key can be entered in OWLCMS instead. See [Connections](./030-AdvancedSystemSettings.md#connections).

### Checking the Connection

Open the address of the tracker in a browser, such as `https://my-comp.fly.dev` or `http://192.168.1.101:8096`. The page only says that it is waiting until OWLCMS has sent the competition. It then shows **Connected** and the number of platforms.

- If OWLCMS or Tracker is stopped, OWLCMS sends the competition again when they reconnect.
- If the page shows **Protocol version mismatch**, update OWLCMS and Tracker to their latest versions.
- After changing flags, pictures or logos, restart OWLCMS so that they are sent to the tracker again.

### Differences with the Built-in Tracker

- The **Plug-ins** menu entry of OWLCMS opens the built-in tracker. Use the address of the remote tracker to open its page.
- The Jury and Checkpoints sections are not listed on the page of a separate tracker.
- Each tracker has its own settings and its own additional plug-ins. They are not shared.
- The built-in tracker uses port 8096. If a separate tracker on the same computer uses the same port, only the built-in one is started.
