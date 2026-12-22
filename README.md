# Aurora

Aurora is Ace's personal Android browser: GeckoView from Mozilla, Kotlin + Jetpack Compose UI, no Chromium and no WebView.
Personal use only, free, no accounts, no ads, nothing leaves the phone except the pages you open (and WhatsApp / Sonar when you tap those buttons).

- Package: `com.ace.aurora`, version 2.9 (versionCode 21)
- Engine: `org.mozilla.geckoview:geckoview:137.0.20250414091429` with the cold-start race guard (same as Bookworm 2.16)
- Look: ink #070B12, emerald #3DDC84, gold #F4C95D, bold serif masthead
- Signing: fixed `aurora.p12` key made once by the workflow and kept in the repo (the demo APK is signed with a different key, so uninstall the demo first)

## What works in 1.0

- GeckoView browsing: address bar accepts a URL or a search (DuckDuckGo), back / forward / home / refresh
- Tabs: open, close, switch, tab count, new tab, new private (incognito) tab, pop-up / target=_blank opens a new tab
- Home screen with hero, shortcuts (YouTube, Scribd, Bookworm, Quran, WhatsApp, Wikipedia) and live stats
- More sheet: Incognito, Downloads, Bookmarks, History, Reader mode, Save as PDF, Find in page, Desktop site, Force dark, Screenshot, Share page, Ask Pally, Detect videos, Reload page, Bookmark, Block ads + trackers
- Downloads: Gecko's download response is streamed to Downloads/Aurora (MediaStore on Android 10+, public Downloads folder on older), with progress and tap-to-open
- Bookmarks + History saved as JSON in the app's files, kept off private tabs
- Reader mode: picks the main article, pulls title, byline and text into a serif reader overlay
- Save as PDF: Gecko's own PDF export saved into Downloads/Aurora
- Find in page: Gecko finder with highlight, count and next / previous
- Force dark: injects a dark stylesheet (basic)
- Screenshot: captures the GeckoView surface and saves a PNG to Downloads/Aurora
- Detect videos: scans the page for `<video>`/`<audio>` tags and sources, iframes (YouTube / Vimeo / other embeds) and same-origin frame media, resource-timing media URLs, og/twitter meta tags, JSON-LD contentUrl, media URLs in the page HTML / player JSON, `.m3u8`/`.mpd` streams and links to media files; the sheet asks "Download with Sonar?" and sends the link to Sonar (package com.ace.songgrab) via intent, also copying it to the clipboard
- Ask Pally: shares the current page title + URL into Pally's WhatsApp chat (wa.me/12132856642), falling back to the Android share sheet
- Ad + tracker blocking: Gecko tracking protection per session plus a built-in ad-shield extension that blocks common ad hosts, plus cosmetic hiding of common ad slots; a counter shows how many were blocked; toggle in the More sheet

## Extensions bundled as assets

- `assets/aurora_ext` - content helper (id `aurora@ace.aurora`): native-messaging port for video detect, reader text, force dark, ping
- `assets/aurora_ads` - ad shield (id `aurora-ads@ace.aurora`): background `webRequest` blocking list

## Build

The workflow copies the shared canvas icon set (`Icons.kt`) from the public `amkderb/aurora-demo` repo before Gradle runs.

GitHub Actions `Build APK` (Gradle 8.9, AGP 8.7.3, Kotlin 1.9.24, Compose BOM 2024.09.03) builds arm64-v8a and armeabi-v7a split APKs and publishes `aurora-arm64-<sha>.apk`, `aurora-arm32-<sha>.apk`, `aurora-<sha>.apk`, `aurora.apk` on the release `latest`.
`Gauntlet` builds an x86_64 emulator APK, installs it on a Pixel 5 API 30 emulator, drives the flows and uploads screenshots and logs.

Never set up for Google Play. Not built yet: profiles, sync.

## What is new in 2.9

- Downloads: pause and resume a running download from the Downloads sheet (the row shows Paused with its progress), and each running row shows its speed and time left (for example 820 KB/s, 0:42)
- Save image: long-press an image link or image and tap Save image to fetch it through the tab with its cookies and save it to Downloads/Aurora
- Full screenshot: More sheet Full screenshot captures the whole page in strips and saves one long PNG to Downloads/Aurora
- Find in page shows how many matches there are and which one you are on (for example 2/7) and says No matches when there are none
- Site permissions: More sheet Permissions on <site> opens a Site permissions sheet with Camera, Microphone, Location and Notifications, each allowed or blocked for that site only
- Bookmark folders: the bookmark editor has a Bookmark folder field, bookmark rows show Folder: <name>, the Bookmarks sheet has an All folders filter, and folders are carried in backup and export
- Add to Home: More sheet Add to Home puts the current page on the phone's home screen as a shortcut (on launchers that support it), without opening the shortcuts editor
- Export reading.html: Settings > Backup saves the reading list as a Netscape reading.html file in Downloads/Aurora
- Pull to refresh toggle: a switch in Settings turns pull-to-refresh on or off, and the More sheet has a per-site Pull to refresh on/off row for the page you are on
- Custom homepage: Settings > Homepage lets you set a Homepage URL (or clear it for the Aurora home) and the home button opens it
- Restore last window: the Tabs sheet keeps the last window you closed and a Restore last window (N tabs) button brings it back
- Reader line spacing: Reader mode has a line spacing control from 1.35x to 2x, remembered with the other reader settings
- Per-tab mute: the Tabs sheet has a Mute tab / Unmute tab button on each tab that pauses media in that tab only
- Saved pages: More sheet Save offline keeps the page's HTML for reading with no connection, and Saved pages lists them to reopen or remove

## What is new in 2.8

- Incognito redesign: while a private tab is active the top bar turns graphite with the spy (hat and glasses) icon and an "Incognito" chip, and the address field goes graphite with a gold rim
- Bottom tabs bar in private mode switches to the incognito look: graphite bar with emerald and gold accents, and the Tabs button becomes an outlined Chrome-style incognito pill with the spy icon and the private tab count
- Private new tab page is a Chrome-style incognito card: "You've gone Incognito", what private tabs keep and don't keep (history, cookies and site data not saved; downloads and bookmarks still saved; network can still see visits) and a Close private tabs button
- Tabs sheet puts private tabs in their own section headed by the spy icon and "Private tabs", draws private cards in graphite with the spy icon, and has a Close all private tabs button; the + Private tab button stays
- The spy icon is a drawn vector icon, no remote asset; the private tab lock and screenshots-off in private tabs stay as they were
- Downloads open when tapped: tapping a row in the Downloads sheet (or the finished notification) opens the file with the app that handles its real type, a content URI with read permission, the right mime worked out by extension (.apk, .zip, .pdf, .mp4 and more win over a wrong server header) and a clear message if no app on the phone can open it
- Download files are checked on save: the whole stream is written and closed, the size on disk is verified above zero, and the sheet keeps the real content URI (MediaStore Downloads on Android 10+, FileProvider below that) instead of a raw file path
- .apk downloads open the installer, with the allow-install-from-Aurora flow when the phone blocks unknown sources yet
- blob: and data: links download, and long-press link downloads fetch through the tab so its cookies and user agent go along; plain connections follow redirects with the page's user agent and referer
- Page zoom: the More sheet has a Page zoom row with minus / plus buttons from 50% to 200% (steps of 25%), applied to pages through the page helper and remembered
- Hide element: More sheet Hide element turns the page into a picker (highlight follows your finger, tap to hide that element); hidden elements are remembered per site and the More sheet shows "Show hidden on <site> (N)" to bring them back
- Fullscreen video: a page that goes full screen (HTML5 video) now hides the status and navigation bars and restores them when it exits
- Clear on exit: Settings > Privacy switch wipes cookies, site data and cache the next time Aurora opens
- Send Do Not Track: Settings > Privacy switch sends DNT: 1 and Sec-GPC: 1 headers from the ad shield extension

## What is new in 2.7

- Detect videos finds YouTube: a m.youtube.com / www.youtube.com watch link, youtu.be, /shorts/ and /live/ page is always listed as a video (watch URL, title and length from the page's player data), so Send to Sonar gets it and NewPipe downloads it
- Detect videos reads window.ytInitialPlayerResponse (videoDetails + streamingData formats) and the inline player JSON, looks inside open shadow roots for late video tags, and re-scans for about 2 seconds when a page has no video at first; the app also scans once more after 2 seconds when 0 were found and the page is still loading
- Link menu Bookmark link: long-press a link to bookmark it (tap again to take it out), next to Read later
- More sheet Pin to home: pins the page you are on straight to the home shortcuts without opening the shortcuts editor
- Reading list sort: Newest / A-Z button on the Reading list sheet
- Address suggestions: the arrow on a suggestion opens it in a new tab

## What is new in 2.6

- Link menu Read later: long-press a link and tap Read later to save it straight to your Reading list (tap it again to take it out)
- Downloads Copy link: every download row has a Copy link button that copies its link to the clipboard
- Home cards open in new tab: each row on the home RECENT, TOP SITES, BOOKMARKS and READ LATER cards has a small arrow button that opens the page in a new tab

## What is new in 2.5

- Open in new tab: the Bookmarks, History and Reading list sheets each have a New tab button on every row, so a page opens in a new tab without losing the one you are on (History rows use a small arrow button next to the remove x)
- Bookmark all tabs: the Tabs sheet has a Bookmark all tabs button that saves every open normal tab as a bookmark, skipping private tabs and ones already bookmarked

## What is new in 2.4

- Import history.html: the History.json import picker now also reads an Aurora `history.html` export (a Netscape history file) and puts its pages back into History instead of treating them as bookmarks
- Ecosia search engine: Settings > Search engine has Ecosia as a sixth built-in engine
- Tabs: Close duplicate tabs in the Tabs sheet closes every tab whose link is already open in an earlier tab, and puts them in Reopen closed tab
- Reader: Save to list / Saved to list in Reader mode adds the article to your Reading list, or takes it out again
- Settings shows the Aurora version in its ABOUT section

## What is new in 2.3

- Export history.html: Settings > Backup has Export history.html, which saves the whole history as a browsable HTML file named `history.html` in Downloads/Aurora (newest first, same Netscape format Aurora and Chrome imports read) and lists it in Downloads
- Home TOP SITES card has a See all button that opens the History sheet
- Home shortcuts editor has a Reset shortcuts button that puts the six default shortcuts back in their original order
- Tabs sheet has a Close private tabs button (shown only while private tabs are open) that closes every private tab at once, keeping your normal tabs
- Settings has an ABOUT section showing the Aurora version and the GeckoView 137 engine

## What is new in 2.2

- Home RECENT card has a See all button that opens the full History sheet
- Export bookmarks as a `bookmarks.html` file (Netscape bookmark format) to Downloads/Aurora, from Settings > Backup; the exported file can be imported back
- Downloads search: the Downloads sheet has a Search downloads field that filters by file name or link, with "No matching downloads" when nothing matches
- Reading list search: the Reading list sheet has a Search reading list field, with "No matching reading list" when nothing matches, and a Clear reading list button at the bottom
- Reader remembers its settings: theme, font (serif / sans) and text size are saved and come back next time

## What is new in 2.1

- Top sites card on home: the home screen shows up to 4 most-visited sites from your history under a TOP SITES card, with each host's visit count; tap one to reopen the last page you had open on it
- Home shortcut reorder: the shortcuts editor has move left and move right arrows on every shortcut so the circles can be put in your order
- Address bar clear button: an X appears in the address bar while you are typing to clear the whole query in one tap
- Read later tick: the More sheet tile shows "Read later ✓" when the page you are on is already saved in the reading list; tap it again to take it out
- Reader reading time: Reader mode shows the estimated reading time (N min read) next to the site name
- Fixes from 2.0: the HTTPS-only, Lock private tabs and search engine switches now update the sheet the moment they are tapped

## What is new in 2.0

- HTTPS-only: Settings > Privacy has an HTTPS-only switch; with it on, typing or opening an http:// link loads it over https:// instead (local addresses like localhost and 192.168.x stay as they are). Backup carries the setting
- Clear cookies and site data: Settings > Data has Clear cookies and site data, which wipes cookies and site storage inside the browser engine for every site
- Clear cache: Settings > Data has Clear cache, which wipes the page and image caches
- Home Reading list card: the home screen shows up to 4 saved Read later pages under a READ LATER card with a See all button that opens the reading list
- Address bar search row: the suggestion list now always opens while typing and ends with a Search <engine> for "..." row (plus an example link hint), so a plain search is one tap
- Reader Share text: Reader mode has a Share text button next to Copy text that sends the article title and text to the Android share sheet

## What is new in 1.9

- Save offline: More sheet > Save offline grabs the page's HTML (doctype + whole document) and saves it as `<page title>.html` in Downloads/Aurora, listed in Downloads like any other save
- Home Bookmarks card: the home screen shows up to 4 recent bookmarks under the shortcuts with a See all button that opens the Bookmarks sheet
- Quick Private tab: a Private button on the hero card opens a private tab straight from home (still asks for the screen lock when Lock private tabs is on)
- History grouped by day: the History sheet puts Today, Yesterday or the date as a header above each day's pages
- Duplicate tab: Duplicate current tab in the Tabs sheet and Duplicate tab in the More sheet copy the page you are on into a new tab (private stays private)
- Close tab: Close tab in the More sheet closes the page you are on and drops you on the next tab
- Bookmarks sort: bookmarks can be flipped between Newest and A-Z with the sort button next to the search field
- Reader Copy text: Reader mode has a Copy text button that copies the article title and full text to the clipboard

## What is new in 1.8

- Pull to refresh: pull down from the top of a page that is scrolled to the top to reload it (asks the page its scroll position first, so it never fires mid-article)
- Downloads badge: the Downloads button on the bottom bar shows a gold count while a download is running
- Tab reorder: move any tab left or right from the Tabs sheet with the arrow buttons on each card
- Reader read-aloud: Listen / Stop button in Reader mode speaks the article title and text with the phone's text-to-speech, stops and releases the engine when the reader closes
- Custom search engines: Settings has a Custom search engine section with Engine name and Engine URL (%s for the query), an Add search engine button, and a Remove button on each one; custom engines become chips you can select like the built-in ones, and searches use your template
- Per-site force dark: More sheet has a Dark on <site> switch next to Desktop on <site>; it overrides the global Force dark for that host (on or off)
- Home recent clear: a Clear button on the RECENT card on the home screen wipes recent history
- Link menu: long-press menu has an Ask Pally about link button that sends the link to Pally's WhatsApp chat
- Backup now carries custom engines and per-site dark settings

## What is new in 1.7

- Bookmarks editor: Bookmarks sheet has an Add bookmark button and an Edit button on every row; the editor has a name field and a link field with Save bookmark and Cancel (links without https:// get it added, blank names fall back to the site name)
- History clear ranges: History sheet now clears just the last hour, everything from today, or all of it
- Downloads Retry: a failed download shows a Retry button that starts the same link again
- Reader mode themes and fonts: Dark, Sepia and Light themes plus a Serif / Sans switch next to A- / A+
- Tabs: Close other tabs button next to Close all tabs, keeping the tab you are on (and putting the rest in Reopen closed tab)

## What is new in 1.6

- Tabs sheet search: type to filter open tabs by title or link, with "No matching tabs" when nothing matches
- History rows have a remove button (x) that deletes that one page from history
- Link menu can download the link or image straight into Downloads/Aurora, with the same progress entry and download notification
- Downloads sheet: each saved file has Share file and Delete file buttons (delete removes the file and its list entry)
- Home More sheet: Copy link, Read later and Reading list tiles; Read later saves the current page to your reading list, Reading list opens it with open and remove actions
- When the page you are on is a PDF or EPUB, More shows "Open this book in Bookworm" to send it straight to Bookworm
- Backup now also carries the reading list

## What is new in 1.5

- Session restore: the open non-private tabs are saved and come back when Aurora is opened again (private tabs are never saved); the tab you were on is the one you land on
- Search inside the Bookmarks and History sheets: type to filter by title or link, with a clear "No matching ..." line when nothing matches
- Per-site desktop layout: More has a "Desktop on <site>" switch next to the site ad switch that remembers the desktop layout for that host only (the global Desktop site switch still works as before)
- Download notifications: a status bar notification shows progress while a download runs and "Download complete" or "Download failed" after it (Settings > Test notification checks it; Android 13+ asks for notification permission once)
- Swipe back and forward: swipe in from the left edge to go back, from the right edge to go forward
- Editable home shortcuts: tap Edit on the home shortcut row to add, rename, change the link or remove shortcuts, or pin the page you are on; the defaults are YouTube, Scribd, Bookworm, Quran, WhatsApp and Wikipedia
- Link menu extras: PDF and EPUB links get "Open in Bookworm", media links get "Send to Sonar"
- Tabs sheet is now a two-column grid of tab cards with title and link
- Private tab lock: Settings > Lock private tabs asks for the phone's screen lock before a private tab opens (needs a screen lock set on the phone)
- Backup now also carries the home shortcuts, the per-site desktop list and the private tab lock setting

## What is new in 1.4

- System back navigates the page history instead of leaving Aurora: back goes to the previous page in the tab, then to the home tab when there is nowhere left to go; sheets, find, reader and the link menu close first
- Address bar now has a reload / stop button and a bookmark star right on the bar (tap to bookmark or remove the bookmark without opening More)
- Long-press a link, image or media element for a link menu: Open in new tab, Open in private, Copy link, Share link
- Tabs sheet has Close all tabs when more than one tab is open
- Fix: Make Aurora default browser now opens the Android role dialog (the request is started with startActivityForResult so the system permission controller gets Aurora's package name; before it closed instantly with nothing shown)
- Screenshots are off in private tabs
- Home footer now shows the real version (was stuck on 1.1)

## What is new in 1.2

- Import from Chrome (Settings > Import from Chrome, and a More sheet shortcut): with root (superuser granted to Aurora) it reads Chrome's own `Bookmarks` JSON and `History` SQLite database straight from `/data/data/com.android.chrome/app_chrome/Default` via `su -c cat`, parses them in the app cache and merges them into Aurora's bookmarks and history; the root path is optional and fails safely with a clear message when there is no root
- Without root: pick a `bookmarks.html` export from Chrome (Netscape bookmark HTML, ADD_DATE parsed) or a Google Takeout `History.json` (`Browser History` array with `time_usec`) from Downloads through the Android file picker
- Shows how many bookmarks and history pages were imported (and how many were already in Aurora) in the sheet and as a toast
- History keeps up to 1000 pages now

## What is new in 1.3

- Default browser: Aurora registers for http/https links (ACTION_VIEW + DEFAULT + BROWSABLE), so Android can route links tapped in other apps to it; the link opens in a tab (the home tab is reused, otherwise a new tab)
- Settings > Default browser and More > Default browser: shows "Aurora is your default browser" or "Aurora isn't your default browser" with a button that opens the system default browser screen (RoleManager ROLE_BROWSER request on Android 10+, default apps settings on older Android)
- Permission cleanup: GeckoView's manifest pulls camera, microphone, location, contacts and vibrate into the merge; Aurora strips them with tools:node="remove" (permissions and hardware features) so the merged manifest holds only INTERNET, ACCESS_NETWORK_STATE, WRITE_EXTERNAL_STORAGE (API 28 and below) and the engine's normal permissions (WAKE_LOCK, MODIFY_AUDIO_SETTINGS, HIGH_SAMPLING_RATE_SENSORS)
