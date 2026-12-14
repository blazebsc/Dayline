// Reads the two portal session cookies for the current tab's site via the
// cookies API (which can see HttpOnly cookies, unlike page JavaScript) and
// copies them as "sk=...; skcsrf=..." for pasting into Dayline on the web.
// Nothing is sent anywhere; the clipboard write is the only output.
const statusEl = document.getElementById("status");

document.getElementById("copy").addEventListener("click", async () => {
  try {
    const [tab] = await chrome.tabs.query({ active: true, currentWindow: true });
    const host = new URL(tab.url).hostname.replace(/^www\./, "");
    const cookies = await chrome.cookies.getAll({ domain: host });
    const valueOf = (name) => (cookies.find((c) => c.name === name) || {}).value || "";
    const sk = valueOf("sk");
    const skcsrf = valueOf("skcsrf");
    if (!sk) {
      statusEl.textContent =
        "No sk cookie found on " + host + ". Sign in to the portal in this tab first.";
      return;
    }
    await navigator.clipboard.writeText("sk=" + sk + "; skcsrf=" + skcsrf);
    statusEl.textContent = "Copied. Switch to Dayline and paste into the sk box.";
  } catch (e) {
    statusEl.textContent = "Could not copy cookies: " + (e && e.message ? e.message : e);
  }
});
