<!--
SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
SPDX-License-Identifier: AGPL-3.0-or-later
-->

# Features

Chronological list of every feature and improvement. Maintained with the `feature-documentator` skill.

* App: Added the welcome screen, in English and French, with the Monica light and dark theme.
* App: Added the instance sheet to choose the Monica server, kept on the device.
* App: Gave the dark theme a night-blue palette with blue buttons, a white logo and a moonlit panda on the welcome screen.
* Instance sheet: An address is now checked against the instance before it is saved, with a clear message when it cannot be used.
* Instance sheet: Release builds only accept instances served over HTTPS.
* Sign in: Added logging in through the instance's own sign-in page in the browser, on the official instance or a self-hosted one.
* Sign up: Added signing up through the instance's registration page, or a message when the instance accepts no new accounts.
* Home: Added a signed-in home showing the person and the instance.
* Session: The session stays signed in across restarts, renews itself silently and survives network loss.
* Session: The app explains when a session expired or was ended from the web.
* Sign out: Added signing out, which ends this phone's session on the instance, even when it was offline.
* Instance sheet: Switching instance while signed in asks first and signs out of the previous instance.
* Vaults: Signing in or creating an account now lands on the list of all your vaults, in the order arranged on the web.
* Vaults: Each vault shows its colour, its initial, its name, its number of contacts and whether it is the default vault.
* Vaults: Added the empty state for an account with no vault, with a button to create the first one.
* Vaults: The list reloads when pulled down, or from the Refresh action of TalkBack and Switch Access.
* Vaults: Added creating a vault with a name, a description and a colour, showing the instance's message when it refuses.
* Vaults: Tapping a vault opens a first vault screen with its name and description.
* Account: The person's initials open a sheet with the instance settings and signing out, replacing the placeholder home.
* Vaults: Vault colours stay readable in the dark theme.
* Vaults: The list of vaults and each vault stay readable without a connection, from a copy kept on the phone.
* Vaults: The list appears at once when the app opens, then updates from the instance.
* Vaults: A line says when what is shown is not up to date, and since when.
* Privacy: The copy kept on the phone is encrypted, never backed up, and erased at sign-out, instance switch, session end, or after 30 days without reaching the instance.
* Vaults: The list follows the web's order, the vault opened last coming first.
* Vaults: Each card says when the vault was last opened.
* Vaults: Each card shows the faces of up to four recent contacts, with their photo or initials, and how many more there are.
* Vaults: Each card counts the dates of the vault this month, overdue ones included.
* Vaults: Without a connection, the cards keep their details and show initials instead of photos.
* Privacy: Contacts' photos are never stored on the phone.
* Vault: Opening a vault shows its dashboard, with the web's four sections: the last life events, the dates needing attention, the favourite people and the people viewed recently.
* Vault: Each section folds and unfolds from its header, and stays as left while the screen is open.
* Vault: The vault's name at the top opens a menu to switch to another vault or go back to all vaults.
* Vault: The dashboard stays readable without a connection, each section from its own copy, and reloads when pulled down.
* Vault: Search, the vault's other tabs and the "see all" buttons are shown, disabled until their screens exist.
* People: The People tab of a vault lists its contacts by name, favourites first under their own header, with each person's photo or initials, their email and phone, and when you last spoke.
* People: Searching filters the list as you type, and the Everybody, Favourites and Partial contacts filters show how many people each holds.
* People: The list loads more people as you scroll, and reloads when pulled down.
* People: The list stays readable without a connection, each filter from its own copy; searching says it needs a connection.
* People: Statistics, sorting, adding a contact, the Things and Knowledge tabs and opening a person are shown, disabled until their screens exist.
* Vault: The Search button of a vault's dashboard opens the vault's search, like the web's Search page.
* Search: Typing finds people by their name, what is written on them and the people linked to them, showing where the words were found.
* Search: The words typed are highlighted, archived people are marked, and more results load as you scroll.
* Search: A choice between this vault and every vault, each person showing their vault.
* Search: Without a connection, the people kept on the phone are searched by name, email and phone, saying the results are partial and how old they are.
* Search: When the instance's search engine is down, the screen says so instead of saying nothing matches.
* Errors: An instance that cannot answer for a moment now says so instead of showing an unexpected answer.
* Contact: Tapping a person in People or Search opens their page, with their face, favourite star, name, age and template.
* Contact: A facts card says when you were last in touch, how many reminders await an answer, and the template used.
* Contact: The Overview tab shows the contact's reminders with All, Overdue, Today and Upcoming filters.
* Contact: The Overview tab shows the immediate family, grouped by parents, children and current partner.
* Contact: The Overview tab shows the groups the contact belongs to, and since when.
* Contact: The Overview tab shows the latest life events of the contact, by year.
* Contact: The tabs follow the contact's own template, each page showing its sections and fields as on the web.
* Contact: The Relationships tab lists everyone linked to the contact, grouped by type, each opening their own page.
* Contact: Call, Message and Email open the phone's own apps with the contact's first phone number or email.
* Contact: The contact's page stays readable without a connection, each part from its own copy, saying it is not up to date.
* Contact: Editing, answering reminders and adding to the contact are shown, disabled until the app can write.
* Contact: Added adding a reminder from the contact's page: a name, a date, how often it repeats and the hour, with the phone's own date and time pickers.
* Contact: A refused reminder shows the instance's reason next to the field concerned; without a connection, the sheet keeps what was typed so it can be sent again.
* Contact: Each field of a template page is drawn by its type, as in the design: Yes/No, chips, paragraphs, labels such as "Mobile", and headings, help texts and dividers.
* Contact: Tapping a phone, email or web address in a page calls, writes or opens it in the phone's own apps.
* Contact: Tapping an address in a page opens it in a maps app.
* Contact: A date followed by a reminder shows a bell.
* Contact: A related person opens their page; a related record shows its kind.
* Contact: A file in a page opens in the phone's app for it; without a connection, it says it is not available offline.
* Contact: Photos in a page show as thumbnails and open full screen.
* Contact: Each entry of a repeating field shows as a card, its answers on two columns, one at large font.
* Privacy: Files opened from a contact are erased with the copy kept on the phone, and photos are never stored.
* Contact: The star on the contact's face marks them as a favourite, or takes the mark off, and People and the vault dashboard follow.
* Vaults: Tapping a person in Favourite people or Recently viewed on the vault dashboard opens their page.
* Contact: The Edit button opens the contact's edit page, as on the web; it shows the last copy without a connection.
* Contact: Correct a contact's name part by part: prefix, first, middle and last name, suffix, nickname and name before marriage. Leaving with unsaved changes asks first.
* Contact: Give a contact a photo from the phone's photos or the camera, or take it off; every screen shows the new face.
* Contact: Move a contact to another template or version, after seeing what moves to Unused answers and which reminders stop.
* Contact: Make a contact partial, with the web's explanation and confirmation.
* Contact: Delete a contact after confirming; People then says who was deleted. The contact that represents you cannot be deleted.
* Contact: "See the whole timeline" opens every life event of the contact, upcoming ones first then each year with its count, loading more while scrolling.
* Contact: The whole timeline can be narrowed to a period (upcoming, past or a year) and to an event type, with "Clear filters" to see everything again.
* Contact: The whole timeline stays readable without a connection, from the last copy kept on the phone, saying it is not up to date.
* Contact: Each section of a contact's tabs has a pencil in its header that opens its fields for editing, each with the input suited to its kind: text, email and phone with their label, number, duration, yes or no, choices, address and country, date with its reminder, a link to another contact or record, a file or a photo, and repeating rows.
* Contact: Saving sends only what changed; what the app or the instance refuses shows under its field, and leaving with unsaved changes asks first.
* Contact: Editing needs a connection; without one the pencils are disabled and the section is still readable from the copy kept on the phone.
* Settings menu: Tapping your account button opens a menu with your photo, name and email, and every settings page of the web grouped as there, those not yet in the app marked "Coming soon".
* Settings menu: Instance settings and Sign out moved into the menu.
* Profile: Your names can be changed and saved together.
* Profile: Your profile photo can be chosen from the phone or removed, and it shows on the account button and in the menu.
* Profile: Your email address can be changed after confirming your password, and the screen says while the new one waits for confirmation.
* Profile: Your account can be deleted after confirming your password, and the welcome screen then says it is gone.
* Profile: Without a connection, your profile is shown from the copy kept on the phone, saying it is not up to date, and changes are disabled.
* Profile: On an older Monica instance, only the names can be changed, and the other sections say the instance needs updating.
* Preferences: Added the Preferences screen to the settings menu, showing the language, time, date and number formats, links, list of vaults and time zone set on the account, with a preview line.
* Preferences: Each language and format choice is saved at once, with its example, and applies to Monica on the web and its emails; the app keeps following the phone.
* Preferences: The time zone can be found by city or country, or taken from the phone with Use my device.
* Preferences: The list of vaults can be shown or skipped, with the web's explanations.
* Preferences: Without a connection, the preferences are shown from the copy kept on the phone, saying it is not up to date, and changes are disabled.
* Preferences: On an older Monica instance, only the list of vaults and Use my device work, and the other rows say the instance needs updating.
* Logs: Added the Logs screen to the settings menu, listing every action that touched the account, newest first, with who did it, when, and from which address, older entries loading while scrolling.
* Logs: The latest five emails sent on behalf of the account show with whether they arrived; tapping one shows the copy that was sent, and Browse all emails lists every one of them.
* Logs: Without a connection, the logs, the emails and the copies already opened are shown from the copy kept on the phone, saying they are not up to date.
* Knowledge: The Knowledge tab of a vault now opens, from the dashboard, People and a contact's page, with how many folders, notes and lists the vault holds.
* Knowledge: Each folder shows its notes and lists together, sorted by title, and when each note was last edited; lists are dimmed and marked "Not in the app yet".
* Knowledge: Tapping a note shows its text formatted as on the web (headings, lists, tasks, quotes, code, tables and links); HTML stays plain text, images show only their description, and only web links open, in the browser.
* Knowledge: Without a connection, the folders and every note already opened are shown from the copy kept on the phone, saying they are not up to date.
* Welcome: Logging in and creating an account now use Monica's hosted service, my.monicahq.com, by default.
* Vaults: The menu that opens from the vault switcher now spans the full width of the screen, scrolls when there are many vaults, and keeps long vault names readable.
* Development: Every CI run offers the debug app as a ready-to-install file named with its version and commit.
* Development: CI runs that can read the repository's secrets also offer the release app, signed with a testing key.
* Development: The debug app installs beside the release app, as "Monica Debug", and newer files update it in place.
* Vaults: The menu at the bottom of the screen now shows icons only, without the text under them, and each place is still read out by screen readers.
* Navigation: Changing screen now uses a short, soft fade instead of a long one, so the app feels faster; nothing animates when the phone's animations are turned off.
* Welcome: A self-hosted instance behind a proxy that requires a client certificate can now be used: the instance sheet offers an optional Client certificate, chosen from the certificates installed on the phone, checked with the address before anything is saved.
* Welcome: The chosen certificate is presented to that instance only, for every request, renewal, photo and file; it is forgotten when the instance changes or the default one is restored, and the hosted service never offers it.
* Welcome: When the instance requires, does not accept, or no longer finds the certificate, the sheet says so and offers to choose another one, without signing you out.
* Navigation: The menu at the bottom of the screen now stays on the Profile, Preferences, Logs and Emails sent screens, with no place highlighted, and takes you to the dashboard, People or Knowledge of the vault you came from; it is absent when no vault was open.
* Settings: The settings menu no longer lists Notifications, Export and import or Billing, which were not available yet; the Account heading, which only held Billing, is gone too.
* Vaults: The menu that opens from the vault switcher is now a rounded card under the top bar, almost as wide as the screen with an even margin on each side, instead of a band across the whole width; it keeps a comfortable width on tablets.
* Contacts: The people linked to a contact (partner, parents, children, friends) now show their profile photo in the Relationships tab and the Immediate family block, with their initials when they have none; photos are never kept in the copy used without a connection.
* Development: A maintainer publishes a release from `main` on demand, with its version, tag and notes written from the commits.
* App: The app's icon is now Monica's logo, the same as on the web.
* Releases: Each release now comes with a signed app file to install, which updates the previous version in place.
* Contacts: Photos of people now stay available without a connection and when the app is reopened: they are kept in the encrypted copy of your data on the phone, erased when you sign out, and a photo shows at once when you come back to a screen instead of appearing after the initials; this includes your own photo and the pictures shown in a contact's pages.
