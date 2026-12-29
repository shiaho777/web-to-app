package com.webtoapp.core.desktopbuilder

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.apkbuilder.BuildFileDigests
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DesktopExportTest {
    @Test
    fun exportOnDevice() {
        val args = InstrumentationRegistry.getArguments()
        val targets = DesktopTarget.entries.filter { args.containsKey(it.name) }
        assumeTrue(targets.isNotEmpty())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val work = File(context.filesDir, "desktop-probe")
        val challenge = UUID.randomUUID().toString().take(12)
        val projectId = "desktop-$challenge"
        val site = File(context.filesDir, "html_projects/$projectId")
        val app = WebApp(
            name = "Orbit Notes",
            url = "",
            appType = AppType.HTML,
            packageName = "org.webtoapp.orbitnotes",
            htmlConfig = HtmlConfig(projectId = projectId, entryFile = "home.html")
        )
        val icon = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        Canvas(icon).apply {
            drawColor(Color.rgb(21, 38, 67))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(101, 235, 192)
                style = Paint.Style.STROKE
                strokeWidth = 19f
            }
            drawCircle(128f, 128f, 78f, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            drawCircle(184f, 73f, 29f, paint)
        }
        val output = File(work, "exports")
        val results = JSONArray()
        try {
            check(File(site, "assets").mkdirs())
            File(site, "home.html").writeText("""
                <!doctype html><html lang="en"><head><meta charset="utf-8">
                <title>Loading</title><link rel="stylesheet" href="assets/style.css"></head>
                <body><main><img src="assets/orbit.png" width="88" height="88" alt="">
                <h1>Orbit Notes</h1><p id="status">Opening notebook…</p>
                <button type="button" id="add">Add note</button><section id="notes"></section>
                </main><script src="assets/app.js"></script></body></html>
            """.trimIndent())
            File(site, "assets/orbit.png").writeBytes(icon.desktopPng())
            File(site, "assets/style.css").writeText("""
                body{background:#152643;color:white;font:19px system-ui;margin:9vh 10vw}
                h1{font-size:48px;margin:18px 0}p{color:#65ebc0}
                button,textarea{font:inherit;border:none;border-radius:12px;padding:12px 20px}
                button{background:#65ebc0;color:#152643;cursor:pointer}
                textarea{display:block;margin-top:20px;width:80%;min-height:90px}
            """.trimIndent())
            File(site, "assets/session.json").writeText(JSONObject().put("id", challenge).toString())
            File(site, "assets/app.js").writeText("""
                document.querySelector('#add').onclick = () => {
                    const note = document.createElement('textarea');
                    document.querySelector('#notes').prepend(note);
                    note.focus();
                };
                Promise.all([document.querySelector('img').decode(),
                    fetch('assets/session.json').then(response => response.json())])
                    .then(([, session]) => {
                        const status = document.querySelector('#status');
                        if (getComputedStyle(status).color !== 'rgb(101, 235, 192)') throw Error('CSS');
                        status.textContent = 'Offline notebook · ' + session.id;
                        document.title = 'WTA-' + session.id;
                    });
            """.trimIndent())
            val builder = DesktopBuilder(context)
            runBlocking {
                for (target in targets) {
                    val template = DesktopTemplate(
                        target,
                        File(work, target.name),
                        requireNotNull(args.getString(target.name))
                    )
                    val file = builder.export(DesktopProject(app), icon, template, output)
                    results.put(JSONObject().put("target", target.name).put("archive", file.name)
                        .put("bytes", file.length()).put("templateSha256", template.sha256)
                        .put("sha256", BuildFileDigests().hash(file)))
                }
            }
            val report = JSONObject().put("fingerprint", Build.FINGERPRINT)
                .put("abi", Build.SUPPORTED_ABIS.first()).put("title", "WTA-$challenge")
                .put("artifacts", results)
            File(output, "android.json").writeText(report.toString(2))
        } finally {
            icon.recycle()
            site.deleteRecursively()
        }
    }
}
