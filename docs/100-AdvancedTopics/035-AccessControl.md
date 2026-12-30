## Access Control

By default, anyone who can reach OWLCMS with a browser can use it. This is usually acceptable on a competition network that is not shared. Set a password if

- OWLCMS runs in the cloud, or
- other people use the same network, for example the video team or the public.

The settings are on the `Administration` page, in the `Security and Audit` tab.

![Security and Audit tab](img/035-AccessControl/SecurityAndAudit.jpg)

This page describes **Simple Access**, the normal mode, where all the officials share one password. OWLCMS also has a **User Accounts** mode, where each person has their own login. That mode is not described here, and the passwords and addresses below are not used when it is active.

### Setting a Password for the Officials

1. Enter the password in **Password for Officials**.
2. Click `Save`.

The password is then required for all the pages used by the technical officials, including the preparation and administration pages. The displays remain open to everyone, unless they are also protected (see below).

To stop requiring a password, clear the field and click `Save`.

### Protecting the Displays

This is seldom needed. Set **Password for Displays** to require a password to open the scoreboards and the other displays. The password for officials also gives access to the displays.

### Restricting the Addresses

You can also restrict the computers that can connect, according to their IP address.

- **Authorized IP addresses for Officials**: only these addresses can use the pages of the technical officials. If there is a password, it is also required.
- **IP Addresses Authorized to Access Displays**: only these addresses can open the displays. If there is a display password, it is also required.

Enter complete numerical addresses, separated by commas, without spaces: `192.168.1.101,192.168.1.102`. Ranges of addresses are not supported.

If OWLCMS runs in the cloud, it sees the public address of the competition site, which is the same for all the computers there. Open https://ip4.me/ from the site to find it.

> Include the address of the computer you are using, otherwise you will lose access. To use the OWLCMS computer itself, include `127.0.0.1`. If you are locked out, the control panel token still works: see [If You Are Locked Out](#if-you-are-locked-out).

### Staying Logged In

When **Allow staying logged in for the day** is checked, the login page offers **Keep me logged in for today**. The password is then not asked again on that browser until midnight, even if OWLCMS is restarted. This is useful for the laptops of the officials and for the display computers.

- Midnight is in the time zone of the competition, if one is set.
- Logging out or changing the password ends it.
- `Forget all remembered browsers` ends it for all the browsers, for example if a laptop is lost.
- The remembered browsers are not included when the database is exported.

### If You Are Locked Out

If you forget the password for officials, or if the list of authorized addresses does not include your computer, log in with the control panel token. It is accepted from any address.

1. Copy the control panel token, using the copy icon on the OWLCMS tab of the control panel.
2. Use the token as the password on the login page for officials.
3. On the `Administration` page, in the `Security and Audit` tab, set a new password or correct the addresses, and click `Save`.

- The token changes each time the control panel starts OWLCMS. Copy it again after a restart.
- The token is not accepted as the password for displays. If that password is forgotten, log in as an official and set a new one.
- If OWLCMS was not started by the control panel, there is no token, unless the `OWLCMS_CONTROLPANELTOKEN` environment variable was set beforehand.

### Settings Made Outside of OWLCMS

The passwords and the address lists can also be set with [configuration parameters](./140-Configuration.md): `OWLCMS_PIN`, `OWLCMS_IP`, `OWLCMS_DISPLAYPIN` and `OWLCMS_DISPLAYLIST`. They have priority over the values on the `Administration` page. For example, while `OWLCMS_PIN` is set, a new password entered on the page is saved but not used. To use it, remove the parameter and restart OWLCMS.
