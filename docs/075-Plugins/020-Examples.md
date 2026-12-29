These three plug-ins show what can be done. Medal Count covers the whole competition: one click gives a document. Team Rankings is a scoreboard, and also gives its results as an Excel file. Lower Third shows what happens on one platform: there is one page for each platform.

## Medal Count

The **Medal Count** plug-in tells how many gold, silver and bronze medals to prepare for each session. It is a good first example of a [plug-in](./010-Plugins.md): there is nothing to set up.

### Producing the Document

1. In OWLCMS, click **Plug-ins** in the menu.
2. Open the **Documents** section.
3. On the **Medal Count** card, click **Generate**. The document opens in a new tab.
4. To print it, use `Print` in the browser menu, or Ctrl-P / Cmd-P. Select `Save as PDF` as the destination to get a PDF.

![The Medal Count card](img/020-Examples/MedalCountCard.png)

To have the document in another language, click **Settings** on the card, select the language, and click **Open**. **Save as Defaults** keeps the language for the next times.

### Reading the Document

The first table has one row for each session, with the number of categories and of medals, and the totals for the competition. It is followed by the categories of each session.

![The Medal Count document](img/020-Examples/MedalCount.png)

- A category that is spread over several sessions is counted once, in the last of these sessions. This is when its results are final. In the example, no medals are needed for F61 B, because its categories are finished in F61 A.
- The medals follow the settings of each championship: medals for the total only, or also for the snatch and the clean & jerk. In the example, there are medals for all three, so a category normally needs three gold medals, three silver and three bronze. See [Championships and Awards](../030-PreCompetitionSetup/050-Championships.md).
- A category with fewer than three athletes only needs medals for the athletes that it has. In the example, the category that is finished in F53 B has two athletes, so there are no bronze medals.
- Athletes who have no session yet are not counted. Neither are those who are not eligible for the individual ranking.

The document shows the competition as it was when it was opened. Reload the page after a change in OWLCMS, for example after the weigh-in or when athletes change session.

## Team Rankings

The **Team Rankings** plug-in shows the teams in winning order, for each championship. It is an example of a scoreboard that you can put on a screen for the public, and that also gives the results in an Excel file.

### Showing the Scoreboard

1. In OWLCMS, click **Plug-ins** in the menu.
2. Open the **Team Scoreboards** section.
3. On the **Team Rankings** card, click **Open**. The scoreboard opens in a new tab.

![The team rankings](img/020-Examples/TeamRankings.png)

The scoreboard goes through the championships by itself: the men's teams, the women's teams, then the mixed teams if the championship has them. When there are too many teams for one page, the next ones are on another page.

- The number of athletes who count for a team, and the points or the scoring system, are those of the championship. There is nothing to set in the plug-in. See [Championships and Awards](../030-PreCompetitionSetup/050-Championships.md).
- An athlete gives points to the team once the session is finished. In the example, 7 of the 8 athletes of ECU have given their points, and the only athlete of CRC has not lifted yet.
- When the teams are ranked by points, **Placings counted**, in the championship, decides whether the snatch, the clean & jerk and the total give points. When more than one does, the points of each are shown before the sum.
- When a team has more athletes than the number who count, those who give the most points are used.
- For the Masters, the IMWA rules are used if they are selected in the competition: only the total gives points, and there are fewer points in the categories with one or two athletes.
- When the teams are ranked by the sum of scores, such as Sinclair or GAMX, there are two scores instead of the points. The *live score* includes the sessions that are not finished, and the *confirmed score*, which gives the ranking, does not.

### Choosing What Is Shown

Click **Settings** on the card. These are the most useful settings:

| Setting | Meaning |
| --- | --- |
| Language | Language of the texts |
| Championship Filter | The championships to show. When none is checked, all are shown. |
| Only Use Total Points | Count only the points of the total, even if the championship also counts the snatch and the clean & jerk |
| Teams Shown | Number of teams to show, from the first. 0 shows all of them. |
| Rows Per Page, Time per Page | How many teams are on a page, and how long it stays |

**Open** shows the scoreboard with what is on the screen, and **Save as Defaults** keeps the values for the next times. To have one championship on each screen, check the championship and click **Open**, without saving: the setting is in the address of the page.

### Getting the Results

In the settings, click **Export Results**. The browser downloads an Excel file with the championships that are checked, or all of them if none is. All the teams are in the file, even if the scoreboard shows only the first ones.

The file has three sheets:

- **Team Rankings**: the teams in winning order, as on the scoreboard.
- **Scoreboard Format**: the athletes who count for each team, with their attempts, their total and the points that they give. The failed attempts are crossed out.
- **Simple Table**: the same athletes, with one row for each, to sort or filter them.

![The athletes of each team, in the second sheet of the exported file](img/020-Examples/TeamResults.png)

The file has the results as they are when you click the button. Export them again once the last session is finished to get the final results.

> The **Team Scoreboard** plug-in, in the same section, has an **Export Results** button too. It is for competitions where you choose the scoring system and the number of athletes in the settings of the plug-in, instead of using those of the championship.

## Lower Third

The **Lower Third** plug-in shows the current athlete over the picture of a camera. It is an example of what you can use as a *browser source* in [OBS Studio](../090-Video/010-OBS.md) when you stream or record a competition.

It is also an example of a [plug-in](./010-Plugins.md) that is specific to a platform: each platform has its own page, which follows what happens there.

### What It Shows

When the page is opened in a browser, there is only the card with the information, on an empty page. In OBS Studio, the page is a browser source that is added on top of the camera: the card is over the picture of the camera, and the camera is seen everywhere else.

![The lower third during a jury review](img/020-Examples/Review.png)

In this example, the second snatch is reviewed by the Adjudication Panel. The referees gave a good lift, two to one, but three of the four jury members disagreed. The last line is for the votes of the review, which are still empty.

Once the panel has voted, the card shows the votes, the final decision and its reason. The attempt is corrected in the line of the snatches.

![The lower third with the final decision](img/020-Examples/Verdict.png)

The information on the card follows the competition:

- **Before a lift**: the name and the team of the athlete, the category, the attempt, the requested weight and the clock. The six attempts and the total are underneath.
- **After a lift**: the decisions of the referees, and the votes of the jury if they are public. The athlete stays on the screen until the jury has voted, and then a few seconds more.
- **During a jury review**: the athlete under review, the votes, then the final decision and its reason.
- **During a break**: the session, the reason for the break and the countdown.

### Opening the Page of a Platform

1. In OWLCMS, click **Plug-ins** in the menu.
2. Open the **Attempt Information** section.
3. The **Lower Third** card has one button for each platform, such as **Platform A** and **Platform B**. Click the button of the platform that the camera shows. The page opens in a new tab.

![The Lower Third card](img/020-Examples/LowerThirdCard.png)

The platform is in the address of the page: `http://192.168.1.100:8096/lower-third?fop=A` is for platform A, and `?fop=B` for platform B. Both pages can be open at the same time, on the same computer or on different ones.

### Adding It to OBS Studio

1. Copy the address of the page of the platform. If OBS Studio is on another computer, use the address of the OWLCMS computer instead of `localhost`.
2. Add `&noExpiry=true` at the end of the address, as in `http://192.168.1.100:8096/lower-third?fop=A&noExpiry=true`. The page then remains up to date while its scene is not shown.
3. In OBS Studio, select the scene that has the camera of the platform. In the Sources panel, click **+** and select **Browser**.
4. Paste the address in `URL`, and set the width to 1920 and the height to 1080.
5. In the Sources panel, move the browser source above the camera. The background of the page is transparent, so the camera is seen around the overlay.

If there is one camera for each platform, do this in the scene of each, with the address of its platform.

The [OBS Setup](../090-Video/010-OBS.md) page explains how to create scenes and add cameras. The other plug-ins can be added in the same way, for example the **Attempt Bar**, which also has a transparent background, or a scoreboard in a scene of its own.

### Changing the Settings

Click **Settings** on the card. The settings are the same for all the platforms.

| Setting | Meaning |
| --- | --- |
| Language | Language of the texts |
| Position | Corner of the picture where the overlay is |
| Font Size | Small, medium or large |
| Result Hold (seconds) | How long the decision stays before the next athlete is shown |
| Colors tab | Colors of the background, the clocks and the requested weight. The slider next to the background color sets how much of the camera is seen through it. |

- **Open A**, **Open B** and so on open the page of a platform with what is on the screen, to try it. If there is only one platform, the button is **Open**.
- **Save as Defaults** keeps the values for all the platforms. Refresh the browser sources to use them.

To make a platform different from the others, for example with another position, change the setting and click the **Open** button of that platform, without saving. The setting is then in the address of the page. Copy that address to the browser source.
