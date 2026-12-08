(function () {
  const NATIVE_APP = "wta_http_status";
  const RETRY_DELAYS = [0, 60];
  let attempt = 0;

  function isErrorReport(report) {
    return !!report && Number.isInteger(report.statusCode) && report.statusCode >= 400;
  }

  function sendNative(report) {
    try {
      browser.runtime.sendNativeMessage(NATIVE_APP, JSON.stringify(report), function () {
        void browser.runtime.lastError;
      });
    } catch (e) {}
  }

  function tryTake() {
    const delay = RETRY_DELAYS[attempt];
    attempt += 1;
    setTimeout(function () {
      let answered = false;
      try {
        browser.runtime.sendMessage({ op: "take", url: location.href }, function (report) {
          answered = true;
          const failed = !!browser.runtime.lastError;
          if (!failed && isErrorReport(report)) {
            sendNative(report);
            return;
          }
          if (attempt < RETRY_DELAYS.length) tryTake();
        });
      } catch (e) {
        if (!answered && attempt < RETRY_DELAYS.length) tryTake();
      }
    }, delay);
  }

  tryTake();
})();
