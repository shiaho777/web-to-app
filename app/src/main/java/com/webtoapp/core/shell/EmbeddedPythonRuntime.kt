package com.webtoapp.core.shell

import android.content.Context
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.python.PythonDependencyManager
import java.io.File

@Synchronized
internal fun prepareEmbeddedPythonRuntime(context: Context) {
    val home = PythonDependencyManager.getPythonDir(context)
    val scope = "python_runtime"
    if (context.assets.list(scope).orEmpty().isNotEmpty()) {
        val marker = File(home, ".runtime_extracted")
        val token = packagedAssetDigest(context, "$scope/lib")
        if (shouldReextractAssets(marker, token) || !File(home, "lib").isDirectory) {
            RuntimeProjectFiles(File(home, "lib")).replace { next ->
                extractAssetsRecursive(context, "$scope/lib", next)
                check(File(next, "python${PythonDependencyManager.PYTHON_VERSION}/encodings/__init__.py").isFile) {
                    Strings.pyRuntimeDownloadIncomplete
                }
            }
            writeExtractionMarker(marker, token)
        }
    } else if (!PythonDependencyManager.isPythonReady(context)) {
        val abi = PythonDependencyManager.getDeviceAbi()
        if ("python3" in context.assets.list("python/$abi").orEmpty()) {
            val bin = File(home, "bin/python3")
            if (!bin.isFile) {
                bin.parentFile?.mkdirs()
                context.assets.open("python/$abi/python3").use { input ->
                    bin.outputStream().use { output -> input.copyTo(output) }
                }
                bin.setExecutable(true)
            }
        }
    }
}
