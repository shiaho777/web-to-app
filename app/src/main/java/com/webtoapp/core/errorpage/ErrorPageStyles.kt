package com.webtoapp.core.errorpage

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

internal object ErrorPageStyles {
    private fun Color.css() = "#" + (toArgb() and 0xffffff).toString(16).padStart(6, '0')

    fun palette(colors: ColorScheme) = with(colors) {
        """
        :root{--page:${surface.css()};--ink:${onSurface.css()};--muted:${onSurfaceVariant.css()};
        --action:${primary.css()};--label:${onPrimary.css()};--card:${surfaceContainerLow.css()};
        --soft:${primaryContainer.css()};--strong:${onPrimaryContainer.css()};--panel:${surfaceContainerHigh.css()}}
        """.trimIndent()
    }

    fun layout(style: ErrorPageStyle) = """
        *{margin:0;padding:0;box-sizing:border-box}
        html{height:100%}
        body{font:15px/1.6 system-ui,sans-serif;background:var(--page);color:var(--ink);display:grid;grid-template-columns:minmax(0,1fr);align-items:center;min-height:100%;padding:24px 20px}
        main{margin:0 auto;width:100%;max-width:440px;text-align:center;overflow-wrap:anywhere}
        h1{font-size:25px;font-weight:650;letter-spacing:-.02em;line-height:1.3;margin:16px 0 8px}
        .subtitle,.auto-retry{color:var(--muted);text-wrap:pretty}
        .error-code{display:inline-block;max-width:100%;color:var(--strong);background:var(--soft);font:600 12px/1.5 monospace;padding:6px 14px;border-radius:18px;direction:ltr}
        .diag-card{margin:20px 0 0;padding:16px 18px;border-radius:20px;background:var(--card);text-align:start;font-size:14px}
        .diag-head{font-weight:600;color:var(--action);margin-bottom:6px}
        .diag-list{padding-inline-start:18px}
        .diag-list li::marker{color:var(--action)}
        .diag-list li+li{margin-top:5px}
        button{font:inherit;color:var(--action);cursor:pointer;border:0;background:none;border-radius:28px;min-height:44px;padding:8px 14px}
        button:active{opacity:.8}
        button:focus-visible{outline:2px solid var(--action);outline-offset:3px}
        .retry-btn{margin-top:22px;padding:12px 32px;font-weight:600;background:var(--action);color:var(--label)}
        .auto-retry,.game-link{display:block;font-size:13px;margin-top:10px}
        .game-link{margin-inline:auto}
        .game-overlay{display:none;position:fixed;inset:0;background:var(--page);flex-direction:column;justify-content:center;align-items:center}
        .game-overlay.active{display:flex}
        .game-header{display:flex;align-items:center;justify-content:space-between;width:min(300px,90vw);padding:8px 0}
        canvas{max-width:94vw;max-height:78vh;touch-action:none}
        .wta-err-actions{display:flex;gap:4px;flex-wrap:wrap;justify-content:center;margin-top:12px}
        .wta-err-btn{font-size:13px;font-weight:550;color:var(--muted)}
        .wta-err-btn[aria-expanded=true]{color:var(--strong);background:var(--soft)}
        .wta-err-details{display:none;width:100%;margin:10px auto 0;padding:16px;border-radius:18px;background:var(--card);text-align:start;direction:ltr;font:12px/1.6 monospace;white-space:pre-wrap;overflow-wrap:anywhere;overflow:auto;max-height:280px}
        ${when (style) {
            ErrorPageStyle.MATERIAL -> ".retry-btn{min-width:45%}"
            ErrorPageStyle.SATELLITE -> "main{text-align:start}.wta-err-actions{justify-content:flex-start}.retry-btn{border-radius:16px}.game-link{margin-inline:0}"
            ErrorPageStyle.OCEAN -> "body{background:var(--card);padding:16px}main{background:var(--page);border-radius:28px;padding:28px 18px}.retry-btn{width:100%}"
            ErrorPageStyle.FOREST -> "main{text-align:start}h1{font:600 29px/1.4 serif}.error-code{background:none;color:var(--action);padding:0}.diag-card{background:none;padding:0}.wta-err-actions{justify-content:flex-start}.game-link{margin-inline:0}"
            ErrorPageStyle.MINIMAL -> ".error-code,.diag-card{background:none;color:var(--muted);padding:0}h1{font-size:21px}.retry-btn{background:var(--soft);color:var(--strong)}"
            ErrorPageStyle.NEON -> "main{text-align:start}h1{font-weight:750;font-size:30px}.retry-btn{width:100%;border-radius:16px}.error-code{background:var(--panel);color:var(--action)}"
        }}
    """.trimIndent()
}
