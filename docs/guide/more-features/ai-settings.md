# AI Settings

Configures the AI backend used by [Agent](/guide/more-features/agent). Open it from [Toolbox → AI Settings](/guide/main-screen/more).

![Connect an AI service before adding a model](../screenshots/ai-settings.jpg)

## First steps

Select a provider, give the key a recognizable alias and test the connection. Add a model your account can use and try a short message in Agent. If only the model call fails, verify the model ID, access and endpoint format. Keep keys out of diagnostic screenshots.

## Provider catalog

The built-in catalog keeps well-known providers only, at most three per category:

- **Recommended** — Google Gemini, OpenRouter.
- **International** — OpenAI, Anthropic, Grok.
- **Aggregator** — Together, Perplexity, Fireworks.
- **Chinese** — DeepSeek, Qwen, GLM. Built-in GLM chat posts to Zhipu's `/api/paas/v4/chat/completions`. A custom key can still override the chat endpoint.
- **Self-hosted** — Ollama, LM Studio, vLLM.

Anything else fits **Custom**: any provider not in the catalog (or removed by a past update) is handled as a custom endpoint, and legacy configs referencing a removed provider migrate to Custom automatically with their base URL preserved.

## API keys

- **Add** provider API keys, each with an optional **alias**.
- Custom endpoints choose an **API format** — Chat Completions (`/chat/completions`), Anthropic Messages (`/v1/messages`), OpenAI Responses (`/responses`), or Google Gemini — and the gateway routes the request by the declared format instead of assuming OpenAI-compat. The **chat endpoint** can be overridden per key.
- **Connection test** — verify a key works (connection OK / fail).
- Keys are stored securely on-device.
- When a provider rate-limits a session, Agent rotates to the next saved key for that provider.

## Saved models

- **Add models** individually or **batch-select** from the available list.
- Configure **model capabilities** and what each model is **available for**.
- A pricing reference helps you pick models.

## Advanced

- **Context capacity** — the context window size used for Agent sessions.

## Notes

Agent won't work until at least one valid API key and model are configured here.
