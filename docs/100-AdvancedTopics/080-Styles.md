# Editing OWLCMS styles with an AI coding agent

OWLCMS display themes are CSS files stored in `local/css`. Each theme is a folder, such as `grid`, `nogrid`, `public`, or `transparent`. You can work with a coding agent to create a theme that inherits the standard layout and changes only the colors or other styles you choose.

In this example, we installed the ChatGPT *application* on our computer.  We are NOT using the browser, because the agent (ChatGPT) needs to be
able to edit files on our behalf.  ChatGPT happens to have a free tier that uses the Luna agent, and this is sufficient for simple theme editing.
You can use any agent application you are comfortable with (Claude Code, or Github Copilot) -- remember that
we need the local agent versions, not the browser.

## User preparation

Do these steps before asking the local agent to edit the theme:

1. In the OWLCMS Control Panel, install the latest OWLCMS version as a new version. Do not update the existing version for this exercise.
2. Click **Import** and select the first entry, **Extract  from Distribution**. This extracts the distribution files that we will customize.

   ![image-20261217111507979](img/080-Styles/image-20261217111507979.png)

   The extracted files will include the installed themes, such as `nogrid` and `public`. The agent prompt below will locate them.

## First prompt for the local agent

After completing the user preparation steps, copy and paste this prompt into the ChatGPT desktop app or your local coding agent. It asks which theme to copy and what to name the new theme, then locates the files extracted by the Control Panel and copies the theme:

```text
I want to create a custom OWLCMS CSS theme using the files installed on this computer. First ask me:
1. Which existing theme should be the source? Usually `nogrid`, but it could be `public` or another installed theme.
2. What should the new theme folder be called? For example, `comp`.

After I answer, locate the OWLCMS files extracted by the Control Panel's **Import from Distribution** action. Check `OWLCMS_INSTALLDIR` first. If it is not set, start with the default OWLCMS version root for this operating system:
- macOS: ~/Library/Application Support/owlcms
- Windows: %APPDATA%\owlcms
- Linux: ~/.local/share/owlcms

Each installed version is a subfolder of that root. Search for `local/css` folders containing the requested theme and files such as `colors.css`; the imported files may be in the new version folder or another folder chosen by the Control Panel. Use the location that contains the newly imported distribution files. If there are multiple plausible locations, show me their paths and ask which one to use. If you cannot find the extracted theme files, stop and ask me where the Control Panel imported them; do not try to extract `owlcms.jar` yourself.

Once the source theme, new theme name, and version folder are clear, copy the entire source theme folder to a sibling folder with the new name under local/css. Do not modify the source folder. If the destination already exists, stop and ask before replacing or merging it. Report the source and destination paths and which files were copied. Then update every CSS file in the new theme to reference the corresponding file in the original theme. All files should reference the original theme; we will use CSS precedence and ordering to override the reference theme.
```

This would look like this in ChatGPT

![image-20261217103751694](img/080-Styles/image-20261217103751694.png)

The agent will create this structure alongside the original theme:

```text
local/css/
├── nogrid/
└── comp/
```

Keep `nogrid` as the reference theme. The agent copies it to `comp` and makes changes only in `comp`, leaving the original theme intact. If a `comp` folder already exists, the agent should inspect it and ask before replacing or merging its contents.

## Change OWLCMS Settings to use the new theme

In OWLCMS, load some data that allows you to check scoreboards and attempt boards.

Set the visual style of the scoreboard to the new theme.

![image-20261217105027752](img/080-Styles/image-20261217105027752.png)

## Ask for Modifications

For example, try this prompt

```text
The light variation of nogrid uses a black text yellow background and an orange background for the current and next athlete names.  Can we adapt nogrid's dark version to do the same
```

We got this behaviour

![image-20261217105249862](img/080-Styles/image-20261217105249862.png)

If we have the scoreboard already opened, and we refresh the page, it is likely that we don't see the changes because the browsers keep a cached copy of the styles.  So we use the `F12` key to open the "developer mode" page, and we go to the `Network` tab to select `Disable Cache`.  

![image-20261217110437147](img/080-Styles/image-20261217110437147.png)

We leave that window open and switch back to the browser.  We can then refresh the page and see what the agent did

![image-20261217105325289](img/080-Styles/image-20261217105325289.png)

We then ask for a second adjustment, removing the blinking on the start number.

![image-20261217110058527](img/080-Styles/image-20261217110058527.png)

Since we still have the cache disabled, we can refresh and see that the change was made.

![image-20261217110639017](img/080-Styles/image-20261217110639017.png)

## Updating OWLCMS

When you use the Update button, or the Import button, the control panel compares your existing files with the new distribution. It will keep the new themes you created, and erase all the files that were not edited.  So on the next update, if you look at the folders, you will only see your changes, and they will propagate up.

If in the future your changes become incompatible with how OWLCMS evolved, you will need to install a new version, do the extraction, and copy your CSS folders, before asking the AI agent to spot and fix the gaps.
