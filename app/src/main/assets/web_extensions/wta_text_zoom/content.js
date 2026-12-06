(async () => {
  let percent;
  try {
    percent = await browser.runtime.sendNativeMessage("wta_text_zoom", "get");
  } catch {
    return;
  }
  if (!Number.isInteger(percent) || percent < 50 || percent > 200) return;
  await browser.runtime.sendMessage(percent);
})().catch(error => console.error("WebToApp text zoom:", error));
