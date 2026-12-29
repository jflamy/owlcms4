The **Medal Count** plug-in tells how many gold, silver and bronze medals to prepare for each session. It is a good first example of a [plug-in](./010-Plugins.md): there is nothing to set up.

## Producing the Document

1. In OWLCMS, click **Plug-ins** in the menu.
2. Open the **Documents** section.
3. On the **Medal Count** card, click **Generate**. The document opens in a new tab.
4. To print it, use `Print` in the browser menu, or Ctrl-P / Cmd-P. Select `Save as PDF` as the destination to get a PDF.

![The Medal Count card](img/020-MedalCount/MedalCountCard.png)

To have the document in another language, click **Settings** on the card, select the language, and click **Open**. **Save as Defaults** keeps the language for the next times.

## Reading the Document

The first table has one row for each session, with the number of categories and of medals, and the totals for the competition. It is followed by the categories of each session.

![The Medal Count document](img/020-MedalCount/MedalCount.png)

- A category that is spread over several sessions is counted once, in the last of these sessions. This is when its results are final. In the example, no medals are needed for F61 B, because its categories are finished in F61 A.
- The medals follow the settings of each championship: medals for the total only, or also for the snatch and the clean & jerk. In the example, there are medals for all three, so a category normally needs three gold medals, three silver and three bronze. See [Championships and Awards](../030-PreCompetitionSetup/050-Championships.md).
- A category with fewer than three athletes only needs medals for the athletes that it has. In the example, the category that is finished in F53 B has two athletes, so there are no bronze medals.
- Athletes who have no session yet are not counted. Neither are those who are not eligible for the individual ranking.

The document shows the competition as it was when it was opened. Reload the page after a change in OWLCMS, for example after the weigh-in or when athletes change session.
