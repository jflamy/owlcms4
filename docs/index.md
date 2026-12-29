# owlcms: Olympic Weightlifting Competition Management System 

> **From Club Meets to IWF Events**
>
> This free program can be used to run a tiny club meet with a laptop and everyday electronics, all the way to a multi-day multi-platform IWF event with compliant refereeing and jury devices.
>
> **Simple and automatic**
>
> The program automatically computes the lifting order, manages the clock and enforces the rules for weight changes. 
>
> **On-site or Cloud**
>
> You can run the program on a laptop at the competition site.  Or if you prefer, in the cloud, without having to install anything, using inexpensive hosting services.
>

### Gallery

<table>
<tr><td><a href="http://u.osmfr.org/m/1156248/" target="_bkank"><img src='img/index/Map.png'></a></td><td>Current Usage (each pin is a city where the software has reported usage last 12 months)<br/><a href="http://u.osmfr.org/m/1156248/" target="_blank">Click on image for an interactive map</a>.<br/>The owlcms competition management system is currently in use in over 95 federations.  See here for <a href="#/100-AdvancedTopics/220-Countries">a list</a></td></tr>
<tr><td><img src='img/index/IMG_5050.jpg'></img></td><td>USA National Championships<br>1500 athletes, 9 days (U11, U13, U15, U17, U20, U23, U25, Open and Adaptive championships)</td></tr>
<tr><td><img src='img/index/ElSalvador.jpg'></img></td><td>National Competition, El Salvador.<br>A simple setup with everyday electronics.</td></tr>
<tr><td><img src='img/index/IMG_6536.jpg' size=250></img></td><td>Club meet, Montreal, Canada.<br>Supports mixed-gender kid groups.  Attempt board shows correct loading for 5kg/10kg bars and 2.5kg/5kg large plates.</td></tr>
<tr><td><img src='img/index/ISG2025a.jpg'></img></td><td>ISG 2025 Games, Riyadh. An IWF Event with 31 countries participating in weightlifting. owlcms provided the on-venue data that was fed to the Games central in Olympic Data Feed (ODF) format.</td></tr>
<tr><td><img src='img/index/tablet.png' size=250></img></td><td>Phones or tablets can be used for <a href="#/060-Refereeing/010-Refereeing.md">refereeing</a>, as well as simple USB or joystick devices.</td></tr>
<tr><td><img src='img/index/IMG_6565.jpg' size=250></img></td><td>For dedicated use, <a href="https://blue-owl.nemikor.com">rules-compliant refereeing and jury devices</a> are commercially available.  Fully documented <a href="https://github.com/jflamy/owlcms-firmata/blob/v24/README.md">build-your-own designs</a> using Arduino boards are available.</td></tr>
<tr><td><img src='img/index/AMW2025.png' size=250></img></td><td>Asian Masters Championship, Doha, Qatar. The program has full support of Masters rules and coefficients.</td></tr>
<tr><td><img src='img/index/Streaming.png' size=250></img></td><td>Multiple simultaneous age groups (South American Championships, Guayaquil, Ecuador)<br /><br /> Built-in customizable live streaming/TV-oriented displays.</td></tr>
<tr><td><img src='img/index/lima.jpg'></img></td><td>PanAm Junior and SouthAmerican  U20/U17/U15 Championships, Lima, Peru.<br>The program  supports simultaneous platforms and displays the multiple rankings for multiple concurrent age group competitions</td></tr>
</table>




### Features

The following list is a sampling of the many features available.  <u>*Click on the images if you wish to view them full-sized*</u>.

- Run a **regular** or **masters** competition, with or without a **jury**.

- **State-of-the-art technology and high performance**: The system runs on very small computers (even Raspberry Pi 5).  Competitions with 6 platforms and 1500 athletes have been run on a normal Intel laptop.  Normal memory usage is well below 1GB even for such a competition.  Only one laptop is used to run the system even when there are multiple platforms.  Data is stored in a relational database.

- Ability to run locally or in the [**cloud**](./010-RunningLocally/060-EquipmentSetup.md#internet-access).  Decisions, timers and sounds are handled locally in the browser to provide better feedback.

- **[Scoreboard](./070-ScoreboardsAndResults/010-Displays#simple-scoreboard)** for the public or warm-up room display.  

     - Current and next lifters are highlighted. 

     -  Leaders from current and previous groups can be shown for multi-group competitions. 

     - The leaders and records sections can be shown or hidden on demand.

     - The ranks for the lifts are shown when medals are awarded for each lift

     ![020_Scoreboard](img/index/records.png ':size=800')

     - The top part of the scoreboard contains the same information as the attempt board, and shows the down signal and decisions.

     ![022_Scoreboard_Decision](img/index/022_Scoreboard_Decision.png)

- **[Lifting order display](./070-ScoreboardsAndResults/010-Displays#lifting-order)**. Useful for the marshal and for regional championships to help newer coaches.  All scoreboards can be displayed with black-on-white or white-on-black depending on the lighting conditions.

    ![Lifting](img/index/025_LiftingOrder.png)
    
- **Multiple age group display**: If athletes can win medals in several categories, a multi-rank scoreboard is available

    ![hvmDyjbdr2](img/index/hvmDyjbdr2.png)

- [**Announcer and Marshal**](./050-RunningACompetition/070-Announcing) screens 

    - The announcer gets all the necessary information clearly laid out.  Athletes are shown in lifting order, with highlights for the current athlete, the next athlete, and the athlete who lifted previously.  Indications are given for the weight required and when changes by the marshal on the current athlete.  All important events are notified (withrawals, record attempts, jury deliberations, etc.)
      ![Announcer](img/index/Announcer.png)
    - For the Marshal, the information about lifts is laid out as on the official cards.  Messages are given for late changes, and the changes are checked for correctness relative to the lifting order. The Marshal also sees the decisions as they are given.  For small competitions, the announcer can also act as marshal.  ![090](img/index/Marshal.png)

- [**Timekeeping**](./050-RunningACompetition/070-Announcing#starting-the-clock) Time can either be [managed by the announcer](./050-RunningACompetition/070-Announcing#starting-the-clock)  (useful for smaller meets) or a dedicated [timekeeper screen](./050-RunningACompetition/070-Announcing#Timekeeper) can be used. The timekeeper screen can be conveniently operated from a phone or tablet.

    <img src="img/index/050_Timekeeper.png" alt="050_Timekeeper.png" style="border-style:solid; border-width: thin" />

- **[Attempt Board](./070-ScoreboardsAndResults/010-Displays#attempt-board)** showing current athlete information, remaining time, weight requested, down signal and decision.

    ![032_Attempt_Running](img/index/032_Attempt_Running.png ':size=350' )  ![038_Attempt_Decision](img/index/038_Attempt_Decision.png ':size=350') 

- **Support for refereeing devices**

  - [**Mobile phones or tablets**](./060-Refereeing/010-Refereeing#mobile-device-refereeing) The easiest way to get started is to use phones or tablets. 
    
      ![mobile_ref](img/index/mobile_ref.png ':size=350')
  
  - [**USB or Bluetooth programmable keypads**](./060-Refereeing/015-RefereeingDevices#usb-or-bluetooth-programmable-keypads). Many people prefer using actual buttons. Programmable keypads send the referee or jury shortcuts to an OWLCMS browser.
    
      ![refereeingSetup](img/index/refereeingSetup.jpg ':size=350')  
  
  - [**Build-your-own MQTT devices**](./060-Refereeing/015-RefereeingDevices#build-your-own-mqtt-devices). The owlcms-firmata project supplies software and schematics for Arduino-based referee, jury and timekeeper devices, including indicators and buzzers.

  - [**Commercial devices**](./060-Refereeing/015-RefereeingDevices#commercial-devices), such as Blue Owl.

  - [**Fully custom MQTT devices**](./060-Refereeing/015-RefereeingDevices#fully-custom-mqtt-devices), using the documented message protocol.

  ![FederationKit](img/index/FederationKit.png ':size=450')![home-built](img/index/home-built.jpg ':size=250')

- **[Athlete-facing display](./070-ScoreboardsAndResults/010-Displays#attempt-board)** (the decision display matches the referee positions as seen from platform). Refereeing keypads are typically connected to this laptop.

    ![044_AF_Down](img/index/044_AF_Down.png ':size=350') ![048_AF_Decision](img/index/048_AF_Decision.png ':size=350')

- [**Plug-ins**](./075-Plugins/010-Plugins). Other scoreboards, which can be used instead of the standard ones, video overlays and documents are included, such as a [medal count](./075-Plugins/020-Examples#medal-count) for each session, [team rankings](./075-Plugins/020-Examples#team-rankings) with their results in Excel, a [lower third](./075-Plugins/020-Examples#lower-third) for video and [accreditation badges](./100-AdvancedTopics/120-Credentials). You can also add your own.

- **[Records](./040-CompetitionSetup/050-RecordsManagement)**  Record information can be provided using Excel files. Records for multiple federations and events can be loaded.  Record is then shown on the scoreboards, and notifications are given to the officials when records are attempted or set.  If a record is improved, the record information is updated.

- [**Integration with video streaming software**](./090-Video/010-OBS). Video-oriented layouts are included that can be customized using standard Web design techniques to achieve a competition-specific look.  Because the layouts are generated by the program itself, there is no delay and no risk of discrepency, and no additional work required at competition time.
    ![Streaming](img/index/Streaming.png)

- [**Jury Control and the seven-person Adjudication Panel**](./060-Refereeing/020-Jury). Supports 3, 4 and 5-member juries, including the TCRR 2026 four-member jury with video playback. Jury Control handles deliberations, challenges, review votes and the Chair's decision.

    ![070_JuryControl](img/index/070_JuryControl.png ':size=350') ![075_AttemptBoard_review](img/index/075_AttemptBoard_review.png ':size=350') ![076_AttemptBoard_reversal](img/index/076_AttemptBoard_reversal.png ':size=350')

- **[Athlete Registration](./040-CompetitionSetup/010-Registration) and [Weigh-in](./050-RunningACompetition/010-WeighIn) screens**, 

- **[Athlete cards](./040-CompetitionSetup/040-PreCompetitionDocuments#athlete-cards)** and **[weigh-in sheets](./040-CompetitionSetup/040-PreCompetitionDocuments#weigh-in-form)** with starting weights

    ![042_AthleteCards](img/index/043_AthleteCards.png)

- [**Upload of registration sheet**](./040-CompetitionSetup/010-Registration#registering-the-athletes) Upload a list of athletes with their team, group, entry totals etc. 

    ![20a](img/index/20a.png)

- Multiple **[Simultaneous Championships](./030-PreCompetitionSetup/050-Championships)**: ability to award separate medals according to age division (e.g. youth vs junior vs senior) .  Simultaneous inclusion of Masters and non-masters groups athletes is possible.

     ![020_ageGroupList](img/index/020_ageGroupList.png)

- [**Competition Parameters**](./030-PreCompetitionSetup/060-Preparation#competition-information) :  screens for defining a competition (general info, location, organizer, etc.) and special rules that apply (for example, enforcing or not the 20kg rule, etc.)
    ![30](img/index/30.png)
    
- **[Multiple fields of play](./030-PreCompetitionSetup/060-Preparation#defining-fields-of-play-platforms)** (platforms): simultaneous competition platforms within the same competition.

  ![IMG_1610](img/index/IMG_1610.jpg)

- [**Team Competitions and Sinclair Competitions**](./070-ScoreboardsAndResults/010-Displays#Top-Teams-Scoreboard).  Team Results are computed in either the IWF points system or as a sum of Sinclair scores. The competition secretary has access to the full details.

  ![image-20261112124809904](img/index/image-20261112124809904.png ':size=350')

    ![image-20261112124711253](img/index/image-20261112124711253.png ':size=350')

  

- **[Countdown timer for breaks](./050-RunningACompetition/070-Announcing#breaks)** (before introduction, before first snatch, break before clean and jerk, technical break)

    ![070_IntroTimer](img/index/070_IntroTimer.png ':size=350')

- Production of **[session results (protocol sheets)](./070-ScoreboardsAndResults/020-ResultDocuments#session-results)**, of interim competition results during the course of the competition, and of the **[final result package](./070-ScoreboardsAndResults/020-ResultDocuments#final-package)**

    ![SessionResults](img/index/SessionResults.png  ':size=350')

- Option to treat the competition as a **[Masters competition](./030-PreCompetitionSetup/020-CompetitionInformationAndRules#competition-rules)** with proper processing of age groups (older age groups presented first)

- **[Video Streaming Scene Switching](./090-Video/040-OBSSceneSwitching)** When using OBS (or similar software) to stream a competition, a special status window can be monitored to switch scenes, trigger replays, or provide information as to the course of the competition (for example, jury deliberation, etc.)

- [**Multiple languages**](./030-PreCompetitionSetup/030-LanguageAndSystemSettings). Currently 29 languages: English (default, US, Canada), Spanish (default, Latin America, Spain, El Salvador, Ecuador), French (default, Canada, France), Portuguese, Russian, German, Swedish, Danish, Finnish, Norwegian, Faroese, Hungarian, Romanian, Polish, Armenian, Hebrew, Arabic, Greek, Japanese, Traditional Chinese, and Estonian.

- **[Scoreboard Styling with a Coding Agent](./100-AdvancedTopics/080-Styles)**  Create a local theme by copying the standard CSS files, inheriting the `nogrid` layout, and changing selected colors with an AI coding agent.

    ![image-20261112124205971](img/index/image-20261112124205971.png)

- Etc.  Refer to the side menu for the full list of topics.
