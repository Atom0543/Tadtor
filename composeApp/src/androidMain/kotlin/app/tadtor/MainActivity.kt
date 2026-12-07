package app.tadtor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CompletableDeferred

/** What the Android parts of the app need from the running activity. */
object Droid {
    lateinit var context: Context
    // the activity showing the app, while there is one; full screen hides its bars
    internal var activity: android.app.Activity? = null
    internal var full = false
    internal var openOne: ActivityResultLauncher<Array<String>>? = null
    internal var openMany: ActivityResultLauncher<Array<String>>? = null
    // the file picker that is open, waiting for the user's choice
    internal var picking: CompletableDeferred<List<Uri>>? = null
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Droid.context = applicationContext
        Droid.activity = this
        Droid.openOne = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            Droid.picking?.complete(listOfNotNull(uri))
        }
        Droid.openMany = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            Droid.picking?.complete(uris)
        }
        // Android 9 and older ask before anything is saved into Download
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
        }
        enableEdgeToEdge()
        setContent {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) { App() }
        }
    }

    override fun onDestroy() {
        if (Droid.activity === this) Droid.activity = null
        super.onDestroy()
    }
}
