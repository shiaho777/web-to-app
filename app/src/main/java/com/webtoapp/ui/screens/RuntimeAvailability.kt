package com.webtoapp.ui.screens

import android.content.Context
import com.webtoapp.core.golang.GoDependencyManager
import com.webtoapp.core.golang.GoToolchainManager
import com.webtoapp.core.nodejs.NodeDependencyManager
import com.webtoapp.core.python.PythonDependencyManager
import com.webtoapp.core.wordpress.WordPressDependencyManager

internal val RuntimeKind.version: String get() = when (this) {
    RuntimeKind.PHP -> WordPressDependencyManager.PHP_VERSION
    RuntimeKind.WORDPRESS -> WordPressDependencyManager.WORDPRESS_VERSION
    RuntimeKind.SQLITE -> WordPressDependencyManager.SQLITE_PLUGIN_VERSION
    RuntimeKind.NODE -> NodeDependencyManager.NODE_VERSION
    RuntimeKind.PYTHON -> PythonDependencyManager.PYTHON_FULL_VERSION
    RuntimeKind.GO -> GoToolchainManager.GO_VERSION
}

internal fun RuntimeKind.ready(context: Context): Boolean = when (this) {
    RuntimeKind.PHP -> WordPressDependencyManager.isPhpReady(context)
    RuntimeKind.WORDPRESS -> WordPressDependencyManager.isWordPressReady(context)
    RuntimeKind.SQLITE -> WordPressDependencyManager.isSqlitePluginReady(context)
    RuntimeKind.NODE -> NodeDependencyManager.isNodeReady(context)
    RuntimeKind.PYTHON -> PythonDependencyManager.isPythonReady(context)
    RuntimeKind.GO -> GoDependencyManager.isGoToolchainReady(context)
}

internal fun RuntimeKind.supported(abi: String): Boolean = when (this) {
    RuntimeKind.PHP, RuntimeKind.GO -> abi == "arm64-v8a"
    RuntimeKind.PYTHON -> abi == "arm64-v8a" || abi == "x86_64"
    else -> true
}
