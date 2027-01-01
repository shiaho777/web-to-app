# AI Settings

Open **Toolbox → AI Settings**. Connect a service, then select a model.

![Connect an AI service before adding a model](../screenshots/ai-settings.jpg)

## Connect a service

1. Under **Services**, select Google/Gemini, OpenAI, DeepSeek, Anthropic/Claude or Ollama. Tap **Add service** for other providers, or choose **Custom** to enter a service URL.
2. Supply a key if required. Ollama normally needs no key. If the service runs on a computer, use an address reachable from the phone. On the phone, `127.0.0.1` refers to the phone itself.
3. For a custom gateway, check the API format, model list and chat endpoints under advanced options. Test and save. If you entered multiple keys, check which key the test covers.

## Verify a model

Add a model under **My models**. Check the service, model ID and intended use. **Catalog** helps you find models. Availability depends on your service.

The connection test only requests the model list. Send a short message in [Agent](./agent) to verify chat. If models load but chat fails, check the chat endpoint, model access and remaining quota. Hide keys in any screenshots you share.
