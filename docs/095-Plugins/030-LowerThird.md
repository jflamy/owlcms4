The **Lower Third** plug-in shows the current athlete over the picture of a camera. It is an example of what you can use as a *browser source* in [OBS Studio](../090-Video/010-OBS.md) when you stream or record a competition.

It is also an example of a [plug-in](./010-Plugins.md) that is specific to a platform: each platform has its own page, which follows what happens there.

## What It Shows

When the page is opened in a browser, there is only the card with the information, on an empty page. In OBS Studio, the page is a browser source that is added on top of the camera: the card is over the picture of the camera, and the camera is seen everywhere else.

![The lower third during a jury review](img/030-LowerThird/Review.png)

In this example, the second snatch is reviewed by the Adjudication Panel. The referees gave a good lift, two to one, but three of the four jury members disagreed. The last line is for the votes of the review, which are still empty.

Once the panel has voted, the card shows the votes, the final decision and its reason. The attempt is corrected in the line of the snatches.

![The lower third with the final decision](img/030-LowerThird/Verdict.png)

The information on the card follows the competition:

- **Before a lift**: the name and the team of the athlete, the category, the attempt, the requested weight and the clock. The six attempts and the total are underneath.
- **After a lift**: the decisions of the referees, and the votes of the jury if they are public. The athlete stays on the screen until the jury has voted, and then a few seconds more.
- **During a jury review**: the athlete under review, the votes, then the final decision and its reason.
- **During a break**: the session, the reason for the break and the countdown.

## Opening the Page of a Platform

1. In OWLCMS, click **Plug-ins** in the menu.
2. Open the **Attempt Information** section.
3. The **Lower Third** card has one button for each platform, such as **Platform A** and **Platform B**. Click the button of the platform that the camera shows. The page opens in a new tab.

![The Lower Third card](img/030-LowerThird/LowerThirdCard.png)

The platform is in the address of the page: `http://192.168.1.100:8096/lower-third?fop=A` is for platform A, and `?fop=B` for platform B. Both pages can be open at the same time, on the same computer or on different ones.

## Adding It to OBS Studio

1. Copy the address of the page of the platform. If OBS Studio is on another computer, use the address of the OWLCMS computer instead of `localhost`.
2. Add `&noExpiry=true` at the end of the address, as in `http://192.168.1.100:8096/lower-third?fop=A&noExpiry=true`. The page then remains up to date while its scene is not shown.
3. In OBS Studio, select the scene that has the camera of the platform. In the Sources panel, click **+** and select **Browser**.
4. Paste the address in `URL`, and set the width to 1920 and the height to 1080.
5. In the Sources panel, move the browser source above the camera. The background of the page is transparent, so the camera is seen around the overlay.

If there is one camera for each platform, do this in the scene of each, with the address of its platform.

The [OBS Setup](../090-Video/010-OBS.md) page explains how to create scenes and add cameras. The other plug-ins can be added in the same way, for example the **Attempt Bar**, which also has a transparent background, or a scoreboard in a scene of its own.

## Changing the Settings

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
