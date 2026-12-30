# Translation Instructions



## Translating the screens and displays

1. For translation, you need to install OWLCMS locally.  Refer to the [Local Setup instructions](../010-RunningLocally/020-LocalDownloads).
2. Use the following link to locate the [Google Drive](https://docs.google.com/spreadsheets/d/1ZRfYHCARnPCnUEVZYo3Y_7qJGS9z7NRVg-Se7z3lHtE/edit#gid=2066926495) that contains the master copy of the translations.  You will need to ask owlcms@jflamy.dev for access, and you may need to create a Google account.
3. When you run the program, the translation file that is used is located in the `local/i18n` folder. To test your translation you will need to use the "File > Download" menu entry and use the CSV format.  You will copy the Google Drive file over that entry to do your tests (detailed instructions below)
4. Each column of `translation4.gsheet`represents a language.  
    - Add your own language by adding a column at the end; use the ISO 639-1 two-letter code for your language -- see the list in https://en.wikipedia.org/wiki/List_of_ISO_639-1_codes  (for example, da is Danish, fr is French, ru is Russian, etc.) 
      - When doing the first translations, you may be asked to use a "rare" language so that users don't see your "in progress" translation.  The rare language will be replaced by the correct one when you have validated the translation
    - You may  have variations per country. For example `fr_CA` is the code for French in Canada, where different words are used and some of the displays are bilingual.
5. Translate the strings in your language. Google sheets saves automatically.
    ![B_GoogleSheet](img/130-Translation/B_GoogleSheet.png)



## Translation Rules

There are 5 things to be careful with (I am using examples from the Spanish translation)

**1) HTML formatting.** 

Some cells contain HTML codes like `<b></b>` for formatting, and use HTML conventions for special characters. For example, `&amp;` is used instead of `&`. Such codes must be preserved in your translation, for example:

```html
El grupo actual para la plataforma se selecciona en la <b><i>Anunciador</i></b> pantalla<br>
```

**2) Sentences with substitution slots {0} {1} ...** 

When the program needs to build a sentence where values need to be inserted, the sentence is written with `{0}` for the first value, `{1}` for the second value, and so on (counting starting at 0 is frequent in computer programming -- this is a convention used by the tools I am using, not my personal choice)

```html
El valor debe estar entre {0} y {1} inclusivo.
```

**3) Grammatical variations for plural**

If you see things like the following, you must NOT translate the word "choice". For example, the following selects what to display depending on whether the try number is 1, 2, or 3. that 1er 2o 3er will be shown in properly formatted format (`<sup>` is for superscript).

 ```html
{0}<sup>{0,choice,1#er|2#o|3#er}</sup> att.
 ```

**4) Number formatting**

If you see things like the following, do NOT translate the word "number", and do not replace the "." with a ",". The programming library I use understands #.# as a numerical format and will put the correct decimal marker for Spanish instead of the period (there will actually be a comma in the output)

```
{0,number,#.#} kg
```

**5) Unicode character codes**

If you see a string that starts with `\u`, it is a way to write down characters that cannot be typed, or that would be swallowed during the processing of the file. So if you see `\u0020` that is just a way to type a space such that it is preserved when the file is read.



## Testing your screen and display translations

5. When ready to test, go to the bottom of the Language and Time Zone tab of the Language and System Settings page and select **Download Official Translations**. OWLCMS uses the public sheet export and writes `local/i18n/translation4.csv` in the selected control panel version. Confirm that these overrides take precedence over the official version until they are removed.

   If the number of rows has fallen by more than 100, OWLCMS asks for confirmation before replacing the current file. This allows for the occasional removal of unused translation keys while warning about an unexpectedly short download.

   **Reload local translation overrides** reloads an existing local file. **Remove local translation overrides** deletes it so that the bundled official file is used again. The public download never changes the source-tree copy. The API response remains the authoritative copy used for releases; in a development source tree with `GOOGLE_SHEETS_API_KEY`, an **Update Translation File** button is shown instead of the other translation buttons.

6. You can also download manually by using the `File` `Download` `Comma-separated values` option from the sheet.![C_Download](img/130-Translation/C_Download.png)

7. For a manual download, use the `Show in folder` option on the downloaded file (or locate your Downloads folder) and <u>rename the file to `translation4.csv`</u>

   ![F_Rename](img/130-Translation/F_Rename.png)

8. Copy or move the file to your local installation

  - Under Windows, [open your installation directory](../010-RunningLocally/010-LocalControlPanel?id=menus) and locate the `local\i18n`  folder (which stands for "internationalization" -- the word has 18 letters between i and n)
   - Under Mac OS and Linux, open where you unzipped the file, and find the `local/i18n` directory
   - Overwrite the file that is currently in the local/i18n location

![H_Replace](img/130-Translation/H_Replace.png)

9. Start the program as usual for your local setup

  - > The files that you have in your `local` directory will have precedence over the files shipped with OWLCMS, so the translation file in `local -> i18n -> translation4.csv` will be used instead of the official one. 

  - Any string you have not translated will come out as `!xx: SomeCode`. This means that there is no value in the row `SomeCode` for the language `xx`.

- **HINT**: If you update the file while the program is running, you can reload the file to see your changes by going to the bottom of the Language and Time Zone tab of the Language and System Settings page and using **Reload local translation overrides**.

- When upgrading with the control panel, `local/i18n/translation4.csv` is copied forward like other local customizations and is listed in the migration report. Use **Remove local translation overrides** to use the translations bundled with the new release, or download again to incorporate changes made after that release.

- By default, OWLCMS obeys your browser settings.  So if your browser is set to have xx as the preferred language, and there are translations available for language `xx`, you will see the `xx` text you provided.
  - If you don't get the right language (for example, my browser is in English, but I need to see French when translating to French), see the [instructions for forcing the language](./140-Configuration)

## Translation updates

After updating your translations, you may wish to send an e-mail to the author at [jf@jflamy.dev](mailto:jf@jflamy.dev) to make sure your changes are pulled in.
