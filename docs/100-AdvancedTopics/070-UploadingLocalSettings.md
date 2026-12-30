### Local Customization

If you want to customize the Excel templates, CSS style sheets, Age Group definitions, the translations, or the sounds, proceed as follows

1. Install owlcms locally

2. Locate the `local` folder where owlcms is installed

3. There is a folder for each kind of items (`agegroups`, `templates`, `css`, `sounds`, etc.)
4. Edit the items you want and test locally

   - Note that for editing CSS style sheets you should activate Developer mode in your Chrome, Edge or Firefox browser (F12). Go to the `Network` tab on the left and <u>disable the cache</u>.  
   - CSS Style sheets are cached for one week, so you may need to clear caches on your display browsers if you fix things during a meet.

> Owlcms attempts to preserve your local files when you re-install a newer version.  It is always prudent, however to create a zip file with your setup, as a backup.  You can also use that zip file for cloud-based setups, as explained below.

### Selecting Which Templates are Shown

You can remove template files from the local folder if you are not using them.  You can also add your own, or change the names to use local or translated names. But by default, owlcms will still show the default files (it has its own copy inside the binary files).  

If you cleanup the local directory, you can tell owlcms to hide the default files using a checkbox in the Customization tab of the Language and System Settings page, see below. Click `Update` to save this setting. When that is checked, owlcms ignores it's own copy. 

Note that the best idea is to create a zip after your cleanup and renaming,  and to upload it to the database as explained below.  In this way, the zip in the database takes precedence over the local folder, and if an update puts back files in the `local` folder, they won't mess things up.

![Show only local templates](img/070-UploadingLocalSettings/ShowOnlyLocalTemplates.jpg)

### Creating a Federation-Oriented setup

To distribute your custom setup, update your kit in the control panel, then use the Rename button to give it a meaningful label (your federation's acronym for example)
![image-20260406162015819](img/070-UploadingLocalSettings/image-20260406162015819.png)

Then you can use the `Save installed OWLCMS version as zip` menu entry to create your kit
![image-20260406162110146](img/070-UploadingLocalSettings/image-20260406162110146.png)

Peoplewill then be able to download your zip and install it using the `Install OWLCMS Version from Zip` in the same menu.

### Uploading to a cloud-based setup

Cloud-based setups are created on demand, and do not include persistent local files.  The local customizations are stored inside the database as a zip file, and unzipped each time the application starts.

In order to use your customized files in a cloud setup, proceed as follows

1. Create a zip file of the `local` folder.

   - We recommend that you make a copy of your local folder in another working area, and only keep the files that you have modified.

   - On Windows, you can right-click, and select Send to > Compressed (zipped) folder from the context menu

   - When creating the zip, you can zip the local folder directly.  owlcms will detect the extra "local" level this creates and deal with it correctly.

2. In the cloud-based application, go to `Prepare Competition > Language and System Settings`, and select the `Customization` tab.

3. Under **Load a local override zip to the database**, click `Select zip file`. In the dialog, select your zip.

   ![Loading the zip](img/070-UploadingLocalSettings/ImportAndRestart.jpg)

4. Click `Import and Restart`. The zip is stored in the database, and OWLCMS restarts to use it. There is no need to use the `Update` button of the page.

   - Nothing is stored until you click `Import and Restart`. Click `Cancel` to leave everything as it was.
   - The restart interrupts all the screens for several seconds. Do not do this during a session.
   - If the file is not a valid zip, or is empty, an error is shown, and OWLCMS does not restart. The zip that was already stored is kept.

To change the files later, load a new zip in the same way. It replaces the previous one completely.

To stop using the zip, click `Delete stored zip file`, and confirm. Restart OWLCMS afterwards, because the translations and scoring coefficients that came from the zip stay in use until then.

The other buttons are described in [Override Resources](./030-AdvancedSystemSettings.md#override-resources).
