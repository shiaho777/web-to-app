browser.runtime.onMessage.addListener((percent, sender) => {
  if (sender.frameId !== 0 || !sender.tab || !Number.isInteger(percent) ||
      percent < 50 || percent > 200) {
    return undefined;
  }
  return browser.wtaTextZoom.set(sender.tab.id, percent);
});
