package com.webtoapp.ui.shell

import com.webtoapp.core.shell.GodotAndroidRuntime
import org.godotengine.godot.GodotActivity

class GodotShellActivity : GodotActivity() {
    override fun getCommandLine(): MutableList<String> = mutableListOf(
        "--main-pack",
        "res://${GodotAndroidRuntime.assetPath}",
        "--fullscreen"
    )
}
