this.wtaTextZoom = class extends ExtensionAPI {
  getAPI(context) {
    return {
      wtaTextZoom: {
        async set(tabId, percent) {
          const tab = context.extension.tabManager.get(tabId);
          const browsingContext = tab.browsingContext;
          if (browsingContext) {
            browsingContext.textZoom = percent / 100;
          }
        },
      },
    };
  }
};
