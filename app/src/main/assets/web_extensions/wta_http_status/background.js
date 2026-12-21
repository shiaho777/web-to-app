const reports = new Map();
const REPORT_TTL_MS = 5000;

function dropExpired(now) {
  for (const [tabId, report] of reports) {
    if (now - report.receivedAt > REPORT_TTL_MS) reports.delete(tabId);
  }
}

function stripFragment(url) {
  if (typeof url !== "string") return "";
  const index = url.indexOf("#");
  return index < 0 ? url : url.substring(0, index);
}

function remember(details) {
  const now = Date.now();
  dropExpired(now);
  reports.set(details.tabId, {
    url: details.url,
    method: details.method,
    statusCode: details.statusCode,
    statusLine: details.statusLine || "",
    responseHeaders: details.responseHeaders || [],
    receivedAt: now
  });
}

function take(tabId, url) {
  const now = Date.now();
  dropExpired(now);
  let key = null;
  if (tabId !== null && tabId !== undefined && reports.has(tabId)) {
    key = tabId;
  } else {
    const wanted = stripFragment(url);
    for (const [id, report] of reports) {
      if (tabId != null && tabId >= 0 && id != null && id >= 0) continue;
      if (stripFragment(report.url) === wanted) {
        key = id;
        break;
      }
    }
  }
  if (key === null) return undefined;
  const report = reports.get(key);
  reports.delete(key);
  return report;
}

browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    if (details.type === "main_frame") reports.delete(details.tabId);
  },
  { urls: ["<all_urls>"], types: ["main_frame"] }
);

browser.webRequest.onHeadersReceived.addListener(
  (details) => {
    if (details.type !== "main_frame" || !(details.statusCode >= 400)) return;
    remember(details);
  },
  { urls: ["<all_urls>"], types: ["main_frame"] },
  ["responseHeaders"]
);

browser.runtime.onMessage.addListener((message, sender) => {
  if (!message || message.op !== "take") return undefined;
  const tabId = sender && sender.tab ? sender.tab.id : null;
  return Promise.resolve(take(tabId, message.url));
});
