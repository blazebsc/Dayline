# Dayline Cookie Helper

A tiny browser extension that copies your portal session cookies (`sk` and
`skcsrf`) to the clipboard, so you can paste them into Dayline on the web
without opening DevTools.

Page JavaScript cannot read those cookies (they are `HttpOnly`), but the
extension `cookies` API can. The extension reads only those two cookie names
from the current tab's site and sends nothing anywhere; the clipboard write
is its only output.

## Install (Chrome, Edge, Brave, Arc)

1. Download this `extension` folder (or clone the repo).
2. Open `chrome://extensions` (Edge: `edge://extensions`, Brave: `brave://extensions`).
3. Turn on **Developer mode** (top-right toggle).
4. Click **Load unpacked** and select this `extension` folder.
5. Pin the extension from the toolbar puzzle-piece menu if you like.

Firefox: `about:debugging#/runtime/this-firefox` → **Load Temporary Add-on** →
select `manifest.json` in this folder. Temporary add-ons are removed when
Firefox restarts; load it again when needed.

## Use

1. In Dayline on the web, open **More → Connect portal**, then **Open portal sign-in**.
2. Sign in to your school portal in that tab.
3. Click the Dayline Cookie Helper icon and press **Copy cookies for Dayline**.
4. Switch back to Dayline, paste into the `sk` box. It splits into both boxes automatically, then press **Connect**.

Treat the pasted cookies like a password while they are on your clipboard.
They are kept only in the Dayline tab's memory and sent through the Worker
proxy to your portal. Only paste them into a deployment you trust, or deploy
your own worker (see the main README).
