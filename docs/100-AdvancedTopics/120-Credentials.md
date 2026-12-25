## Creating Accreditation Badges

Accreditation badges for athletes, coaches and technical officials are produced by the **Credentials** document of the [Tracker](./170-Tracker.md). The badges are laid out from Excel templates: you design a badge in Excel, and the tracker fills it for each person with the data from OWLCMS, then lays out the badges on the paper.

![Badges](img/120-Credentials/Badges.png)

The data comes from the Athletes, Coaches and Technical Officials pages of OWLCMS. Flags, pictures and logos come from the OWLCMS `local` folder (see [Flags and Pictures](./090-FlagsPictures.md)); the tracker requests fresh copies each time the document is produced.

## Producing the Badges

On the tracker home page, in the Documents section, click the `Options` button of the Credentials card.

![AthletesTab](img/120-Credentials/AthletesTab.jpg)

The Athletes, Coaches and Officials tabs have the same structure:

- **Print … Badges**: include these people in the document. The document contains the badges of all the checked tabs, in the order athletes, coaches, officials.
- **Template**: the Excel template used for these badges. The `Download`, `Open` and `Upload` buttons act on the selected template (see [Managing the Templates](#managing-the-templates)).
- **Filters**: restrict the badges, for example to reprint a single badge. All the filters that are filled must match.
  - The Name filter keeps the people whose name contains the text typed (upper/lower case and accents are ignored).
  - The Team, Session and Federation filters keep the people of the checked entries. Nothing checked means no restriction.

The Layout tab defines how the badges are placed on the paper.

![LayoutTab](img/120-Credentials/LayoutTab.jpg)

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
- **Include Background Image** draws the [background picture](#background-picture) behind every badge. It is checked by default.
- **Show Grid** draws the cells of the template over the badges, with their names (C3, E10...), to compare with Excel.

Click `Open` to produce the document in a new browser tab. The options dialog stays open, so you can change the filters and produce other badges.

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

A picture named `background` in the `plugins/credentials/templates` folder of the tracker is drawn behind every badge. It can be an SVG, PNG or JPEG file: `background.svg`, `background.png`, `background.jpg` or `background.jpeg`. If there are several, the first one in that order is used.

- One picture is used for all the templates. It fills the badge and is scaled with it, whatever the Page Layout. If its proportions differ from those of the badge, the edges are cut off. For the provided templates, 1240 x 1748 pixels fits exactly.
- The background is only seen through cells that have no fill. Cells filled with white hide it.
- The tracker provides a faint IWF logo as `background.svg`. Replace it with your own picture, or delete it. To print without it, uncheck **Include Background Image**.
- If there were already templates in the folder, `background.svg` is not added: copy your picture there.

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

The templates are in the `plugins/credentials/templates` folder of the tracker. When that folder holds no template, the tracker puts the provided ones there as it starts: `Athletes_A4.xlsx`, `Coaches_A4.xlsx` and `TOs_A4.xlsx`. They are then yours to change, add to or remove.

- `Download` saves the selected template on your computer, so you can modify it.
- `Upload` sends a modified template to the tracker. A template with the same name replaces the one in the folder; a template with a new name is added to the lists. The template is checked before it is accepted.
- `Open` opens the selected template in Excel. This only works when the tracker runs on the same computer as the browser. Save the file in Excel, then produce the document again to see the result.

The control panel keeps the `plugins` folder when it updates the tracker to a new version. To get the provided templates again, move all the templates out of the folder and restart the tracker. On a tracker running in the cloud without a persistent volume, your changes are lost when the tracker is restarted: keep your own copy.

If you have templates from an earlier version of the tracker in its `local/credentials` folder, copy them to `plugins/credentials/templates`.
