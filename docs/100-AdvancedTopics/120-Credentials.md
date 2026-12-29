## Creating Accreditation Badges

Accreditation badges for athletes, coaches and technical officials are produced by the **Credentials** [plug-in](../075-Plugins/010-Plugins.md). You can keep separate settings and files for each competition, and change the templates. The badges are laid out from Excel templates: you design a badge in Excel, and the plug-in fills it for each person with the data from OWLCMS, then lays out the badges on the paper.

![Athlete badges with cut marks](img/120-Credentials/Badges.png)

The data comes from the Athletes, Coaches and Technical Officials pages of OWLCMS. Flags, pictures and logos come from the OWLCMS `local` folder (see [Flags and Pictures](./090-FlagsPictures.md)); fresh copies are requested each time the document is produced.

## Setting Up a Competition

In OWLCMS, click **Plug-ins** in the menu, then open the **Documents** section. The first time, the Credentials card says that there are no settings yet.

1. Click **+** on the card.
2. Enter a name, such as `Junior Championships`. It is created with the provided templates and background picture, and its settings open.

Each name in the list of the card has its own templates, background picture and settings. You can prepare the badges of several competitions in advance. A name does not have to be a competition: it can also be another style of badge, another language, or another paper size.

- The **list** selects the competition. **Open**, on the card, produces its badges with the saved settings.
- The **cogwheel** opens the settings of the selected competition.
- **+** creates a new one, from the provided files.

![The Credentials card](img/120-Credentials/Card.png)

## Producing the Badges

Select the competition in the list, and click the cogwheel.

![The Officials tab](img/120-Credentials/OfficialsTab.png)

The Athletes, Coaches and Officials tabs have the same structure:

- **Print … Badges**: include these people in the document. The document contains the badges of all the checked tabs, in the order athletes, coaches, officials.
- **Template**: the Excel template used for these badges. The `Download`, `Open` and `Upload` buttons act on the selected template (see [Managing the Templates](#managing-the-templates)).
- **Filters**: restrict the badges, for example to reprint a single badge. All the filters that are filled must match.
  - The Name filter keeps the people whose name contains the text typed (upper/lower case and accents are ignored).
  - The Team, Session and Federation filters keep the people of the checked entries. Nothing checked means no restriction.

The Layout tab defines how the badges are placed on the paper.

![The Layout tab](img/120-Credentials/LayoutTab.png)

| Page Layout                | Paper                  | Badges                     |
| -------------------------- | ---------------------- | -------------------------- |
| A4 1 per page (A6)         | A4                     | 1 A6 badge, centered       |
| A4 2 per page (A6)         | A4, landscape          | 2 A6 badges                |
| A4 4 per page (A6)         | A4                     | 4 A6 badges                |
| Letter 1 per page (4x6 in) | Letter                 | 1 badge 4x6 in, centered   |
| Letter 2 per page (4x6 in) | Letter, landscape      | 2 badges 4x6 in            |

- Each badge is centered in its space (A6 or 4x6 in), and made as large as possible while keeping its proportions, with a small margin.
- **Cut Marks** draws crop marks at the corners of the badges. On *A4 4 per page*, the badges touch each other, so dashed guide lines are drawn instead.
- **Language** is used for the translated texts, and for dates and numbers.
- **Show Grid** draws the cells of the template over the badges, with their names (C3, E10...), to compare with Excel.

The Background tab shows the [background picture](#background-picture).

The buttons at the bottom are:

- `Open` produces the document in a new browser tab, with what is on the screen, saved or not. The settings stay open, so you can change the filters and produce other badges.
- `Save` keeps the settings for the next times.
- `Close` closes the settings. What was not saved is forgotten.
- `Copy As New` saves what is on the screen, and the files, under a new name. You stay on the competition that you were editing.
- `Download` gives the settings and the files as a zip file, to unpack in the `tracker/settings` folder of another OWLCMS.
- `Delete` deletes the settings and the files of the competition, after a confirmation.

### Example: Printing a Single Badge

To print the badge of one official, as in the picture above:

1. In the Athletes and Coaches tabs, uncheck **Print Athletes Badges** and **Print Coaches Badges**.
2. In the Officials tab, check **Print Officials Badges**, and type the name in the Name Filter.
3. Click `Open`. The document only has that badge. There is no need to click `Save`: the filter would then also be used the next time.

![A single badge](img/120-Credentials/SingleBadge.png)

## Printing

Print the document from the browser (`Print` in the browser menu, or Ctrl-P / Cmd-P). The paper size and the margins are set by the document.

- Select the paper that matches the Page Layout (A4 or Letter).
- Keep the scale at 100% (`Default` in Chrome). Do not use "Fit to page".
- To produce a PDF, select `Save as PDF` as the destination.

## Preparing the Pictures

Each badge shows the picture of the person, if there is one. The picture is scaled to fit its cell, without distortion.

- Athlete and coach pictures are named with the membership number (`local/pictures/4123.jpg` for membership 4123). Technical official pictures are named with the federation ID.
- For best results, all pictures should have the same proportions, and match the proportions of the picture cell in the template. We recommend square pictures.
- The OWLCMS repository includes a Python script that uses face detection to crop pictures. Refer to [CROP_README](https://github.com/jflamy/owlcms4/blob/HEAD/owlcms/scripts/credentials/CROP_README.md) on how to use `crop.py` to crop all your pictures to a square format (`--target 1 1`) using face detection (`--face-detect`).

## Designing a Template

![Template](img/120-Credentials/Template.jpg)

A template is an ordinary Excel file. What you see in Excel is what is printed on the badge.

- **The badge** is the print area of the sheet (Page Layout > Print Area). If there is no print area, it is the area that contains data.
- **The proportions** of the badge should match the space it is printed in, so that the margin around the badge is the same on all sides: width / height = 0.707 for A6 (the A4 proportion), 2/3 for 4x6 in. In the provided templates, the width of columns B and H and the height of rows 2 and 20 have been adjusted to give exactly the A4 proportions. If you add or resize rows or columns, adjust these to keep the proportions.
- The paper size, margins and scaling of the Excel page setup are not used: the Page Layout option decides.
- Keep a margin of about 3 to 5 mm inside the badge edges. Avoid a frame close to the edges of the badge: cutting is never perfect, and the frame would show it.

### Text

Cells contain text, or expressions in `${...}` that are replaced by the data of each person (see [Expressions](#expressions)).

- Fonts, sizes, colors, fills, borders, alignment and merged cells are reproduced.
- If *Shrink to fit* is set on a cell (Format Cells > Alignment), a text that is too long is first shrunk on one line, then wrapped on several lines. This is useful for the competition name and for long athlete names.
- If *Wrap text* is set, a text that is too long is wrapped, then shrunk if it is still too high.

### Pictures

There are three kinds of pictures.

- **Pictures that change from badge to badge**: the picture and the flag of each person, in a cell that contains only `${athlete.picture}` or `${athlete.flag}` (`coach.` or `to.` in the other templates). They come from the `local/pictures` and `local/flags` folders of OWLCMS.
- **Pictures imported from OWLCMS**: the same picture on every badge, in a cell that contains only `${logo("leftTop")}`. The picture comes from the `local/logos` folder of OWLCMS (`leftTop.png`, or another image format), so the same template can be used for several competitions.
- **Fixed pictures** (QR codes, sponsors): inserted in the template with Excel's Insert > Pictures, either *Place in Cell* or *Place over Cells*. They are printed exactly as placed.

For the first two kinds:

- The picture is scaled to fit the cell (or the merged cells), without distortion, and placed according to the alignment of the cell.
- The borders of the cell are drawn around the picture. If there is no picture, nothing is drawn, not even the borders.

### Background Picture

The same picture is drawn behind every badge. A faint IWF logo is provided. The Background tab of the settings shows the picture that is used. The provided one is so faint that it is hard to see in the small preview.

![The Background tab](img/120-Credentials/BackgroundTab.png)

The buttons next to the picture are only for the picture:

- `Upload` replaces it. The picture can be an SVG, PNG or JPEG file, with any name. It is used right away, without `Save`.
- `Download` saves the picture on your computer. The other `Download` button, at the bottom, is for all the settings and files.
- To print without a background, uncheck **Include Background Image**.

One picture is used for all the templates of the competition. It fills the badge and is scaled with it, whatever the Page Layout. If its proportions differ from those of the badge, the edges are cut off. For the provided templates, 1240 x 1748 pixels fits exactly.

The background is only seen through cells that have no fill. Cells filled with white hide it.

## Expressions

The expressions use the [angular-expressions](https://github.com/peerigon/angular-expressions) syntax, which is close to JavaScript. A missing value gives an empty text; it is not an error. An expression that cannot be evaluated is shown above the badges, with the cell where it is, and is not printed.

### Values Used in the Templates

| Expression                                                  | Templates        | Meaning                                                      |
| ----------------------------------------------------------- | ---------------- | ------------------------------------------------------------ |
| `competition.competitionName`                               | all              | Name of the competition                                      |
| `athlete.fixedName`, `coach.fixedName`, `to.fixedName`      | all              | LASTNAME, Firstname                                          |
| `athlete.team`, `coach.team`                                | Athletes, Coaches | Team                                                        |
| `to.federation`                                             | Officials        | Federation of the official                                   |
| `to.translatedRole`                                         | Officials        | Accreditation role, translated                               |
| `athlete.group`                                             | Athletes         | Session name                                                 |
| `athlete.group.competitionTime`                             | Athletes         | Start of the session (use with the `date` and `time` filters) |
| `athlete.custom1`, `athlete.custom2`                        | Athletes         | Custom fields                                                |
| `athlete.picture`, `coach.picture`, `to.picture`            | all              | Picture of the person (`local/pictures`)                     |
| `athlete.flag`, `coach.flag`, `to.flag`                     | all              | Flag of the team or federation (`local/flags`)               |
| `t("Athlete")`, `t("Coach")`, `t("Group")`                  | all              | Text in the language of the document. Any translation key can be used. |
| `logo("leftTop")`, `logo("rightTop")`                       | all              | Picture from `local/logos` (any image format)                |

### Filters

Filters transform a value. They are written after a `|`, for example `${athlete.group.competitionTime | date}`. They use the language of the document.

| Filter                 | Example                                           | Result (English)   |
| ---------------------- | ------------------------------------------------- | ------------------ |
| `upper`                | `${athlete.team \| upper}`                         | CAN                |
| `lower`                | `${athlete.team \| lower}`                         | can                |
| `date`                 | `${athlete.group.competitionTime \| date}`         | 8/26/26            |
| `date:"long"`          | `${athlete.group.competitionTime \| date:"long"}`  | August 26, 2026    |
| `time`                 | `${athlete.group.competitionTime \| time}`         | 11:00 AM           |
| `number:2`             | `${athlete.bodyWeight \| number:2}`                | 88.40              |

The `date` and `time` filters accept `"short"` (the default), `"medium"`, `"long"` and `"full"`.

Methods such as `athlete.team.toUpperCase()` are not allowed, for security reasons: use the filters instead.

## Managing the Templates

Each competition has its own copy of the provided templates: `Athletes_A4.xlsx`, `Coaches_A4.xlsx` and `TOs_A4.xlsx`. They are yours to change, add to or remove. The buttons are next to the Template list, in the Athletes, Coaches and Officials tabs.

- `Download` saves the selected template on your computer, so you can modify it.
- `Upload` adds a template to the lists. The template is checked before it is accepted. If there is already one with the same name, you are asked before it is replaced. An uploaded template is available right away, without `Save`.
- `Open` opens the selected template in Excel. This only works when the browser runs on the OWLCMS computer. Save the file in Excel, then produce the document again to see the result.

To get the provided templates again, create another competition with **+**.

### Where the Files Are

The templates and the background picture are in the `tracker/settings/credentials/<competition>/files` folder of the OWLCMS version. To see it, use the `Files` button next to the version in the control panel. The files can also be changed there.

The control panel copies the settings and the files when it updates OWLCMS. On a [tracker running in the cloud](./170-Tracker.md) without a persistent volume, your changes are lost when the tracker is restarted: use `Download` in the settings to keep a copy.

### Templates From an Earlier Version

If you have templates from Tracker 3, create a competition with **+**, then use `Upload` for each template. They are in the `local/credentials` or the `plugins/credentials/templates` folder of the earlier tracker. The `img()` function no longer exists: insert a [fixed picture](#pictures) in the template instead, or use the background picture.
