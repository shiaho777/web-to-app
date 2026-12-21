package dev.webtoapp.entry;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import java.io.DataInputStream;
import java.io.IOException;

public final class Launcher extends Activity {
    private AlertDialog missingHost;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null && state.getBoolean("waiting")) return;
        try (DataInputStream input = new DataInputStream(getAssets().open("entry"))) {
            String host = input.readUTF();
            String help = input.readUTF();
            String download = input.readUTF();
            String cancel = input.readUTF();
            String url = input.readUTF();
            try {
                startActivityForResult(new Intent("com.webtoapp.entry.OPEN_V1")
                    .setClassName(host, "com.webtoapp.core.lightentry.EntryLaunchActivity"), 1);
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                missingHost = new AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
                    .setMessage(help)
                    .setPositiveButton(download, (dialog, which) -> {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                        } catch (ActivityNotFoundException missingBrowser) {
                            android.widget.Toast.makeText(this, url, android.widget.Toast.LENGTH_LONG).show();
                        }
                    })
                    .setNegativeButton(cancel, null)
                    .setOnDismissListener(dialog -> finish())
                    .show();
            }
        } catch (IOException invalid) {
            finish();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 1 && missingHost == null) finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("waiting", missingHost == null);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        if (missingHost != null) {
            missingHost.setOnDismissListener(null);
            missingHost.dismiss();
        }
        super.onDestroy();
    }
}
