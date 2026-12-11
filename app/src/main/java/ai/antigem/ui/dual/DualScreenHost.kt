package ai.antigem.ui.dual

import android.app.Presentation
import android.content.Context
import android.content.ContextWrapper
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * Duo: whether the workbench is actually rendered on a secondary display.
 *
 * The chat screen reads [active] to drop its own composer: with the workbench on the lower screen there
 * is exactly one input field in the whole app, so the system IME can only land on the lower screen.
 * When the second display is missing or the Presentation cannot be shown this stays false and the chat
 * screen keeps its composer (fallback - otherwise the app would have no way to type at all).
 *
 * A plain observable state instead of a CompositionLocal: the flag is written by the Presentation host
 * and read from a different composition branch, so it has to outlive both.
 */
object DualWorkbenchState {
    val active = androidx.compose.runtime.mutableStateOf(false)

    /**
     * The workbench's back handler: closes whatever panel is open on the lower screen and returns true when it did.
     * The Presentation uses it for the back key so that back never dismisses the workbench itself (see
     * [WorkbenchPresentation.onBackPressed]).
     */
    var onBack: (() -> Boolean)? = null

    /**
     * The lower composer has text in it: the upper screen's 24dp status strip shows "正在输入…" from this. A plain
     * observable state again - written by the workbench's composition, read by the chat's.
     */
    val typing = androidx.compose.runtime.mutableStateOf(false)

    /**
     * Height of the lower screen's keyboard, in px (0 when it is closed). A Presentation window is not resized by the
     * IME, so the workbench pads itself by this much: the composer shrinks and the send button stays just above the
     * keyboard instead of underneath it.
     */
    val imeHeightPx = androidx.compose.runtime.mutableIntStateOf(0)

    /** A tool approval is waiting: the question panel steps aside for it (as on the upper screen). */
    val approvalsPending = androidx.compose.runtime.mutableStateOf(false)
}

/**
 * Hosts [content] on every non-default display, as a [Presentation].
 *
 * @param onActiveChanged called with true once at least one presentation is showing, false when all are gone.
 */
@Composable
fun DualScreenHost(
    onActiveChanged: (Boolean) -> Unit = {},
    content: @Composable (Display) -> Unit,
) {
    val context = LocalContext.current
    val activity = context.findComponentActivity()
    if (activity == null) {
        // no Activity underneath (e.g. a preview): nothing to attach lifecycle owners to
        DisposableEffect(Unit) { onActiveChanged(false); onDispose { } }
        return
    }

    val displayManager = remember(activity) {
        activity.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    }
    if (displayManager == null) {
        DisposableEffect(Unit) { onActiveChanged(false); onDispose { } }
        return
    }

    var secondaryDisplays by remember { mutableStateOf(secondaryDisplaysOf(displayManager)) }
    var shown by remember { mutableStateOf(0) }
    val currentContent by rememberUpdatedState(content)
    val currentOnActiveChanged by rememberUpdatedState(onActiveChanged)

    DisposableEffect(displayManager) {
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                secondaryDisplays = secondaryDisplaysOf(displayManager)
            }

            override fun onDisplayRemoved(displayId: Int) {
                secondaryDisplays = secondaryDisplaysOf(displayManager)
            }

            override fun onDisplayChanged(displayId: Int) = Unit
        }
        displayManager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose { displayManager.unregisterDisplayListener(listener) }
    }

    // one Presentation per secondary display; recreated only when the display list changes
    DisposableEffect(secondaryDisplays) {
        val presentations = mutableListOf<WorkbenchPresentation>()
        shown = 0
        secondaryDisplays.forEach { display ->
            try {
                val presentation = WorkbenchPresentation(
                    context = activity,
                    display = display,
                ) { currentContent(display) }
                presentation.show()
                presentations += presentation
                shown++
            } catch (t: Throwable) {
                // a display that refuses a Presentation (or the owner disappearing) must never
                // break the chat on the main screen
                android.util.Log.w("DualScreenHost", "presentation failed on ${display.displayId}", t)
            }
        }
        currentOnActiveChanged(presentations.isNotEmpty())
        onDispose {
            presentations.forEach { runCatching { it.dismiss() } }
            presentations.clear()
            currentOnActiveChanged(false)
        }
    }
}

private fun secondaryDisplaysOf(displayManager: DisplayManager): List<Display> =
    displayManager.displays.orEmpty().filter { it.displayId != Display.DEFAULT_DISPLAY }

/**
 * The context the workbench's Compose tree is built with: the Activity's own.
 *
 * Every other choice crashes when the workbench opens a window of its own. The Presentation's context is a
 * TYPE_PRESENTATION (2037) one, a type-2 window context throws "window type is 2, LayoutParams 2005" the first time
 * a Toast or a Popup appears, and `createWindowContext(2005)` comes back as a 1003 context, which toasts reject too.
 * With the Activity's context Toasts and Popups work; they are simply attached to the Activity. The workbench therefore
 * draws its own panels instead of using Compose Dialogs or menus, so nothing it opens ends up on the upper screen.
 */
private fun windowContextFor(presentationContext: Context, display: Display): Context = presentationContext

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}

/**
 * A Presentation whose Compose content gets the Activity's lifecycle, ViewModel store and saved-state
 * registry: Compose refuses to compose (and ViewModel-backed composables throw) without them.
 */
private class WorkbenchPresentation(
    context: Context,
    display: Display,
    content: @Composable (Display) -> Unit,
) : Presentation(context, display) {

    init {
        val owner = context as ComponentActivity
        // back must never destroy the workbench: it goes to the screen's own panels instead
        setCancelable(false)
        setCanceledOnTouchOutside(false)
        // Compose needs a context that can host type-2 windows on this display: the Presentation's own context is a
        // TYPE_PRESENTATION (2037) one, and any Dialog opened from the workbench (bottom sheets, pickers) would throw
        // "Window type mismatch". A window context for the display and TYPE_APPLICATION keeps those windows on the
        // lower screen instead of popping them up on the upper one.
        val workbenchContext = windowContextFor(this.context, display)
        val view = ComposeView(workbenchContext).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
        }
        view.setContent {
            // file/photo pickers and every other rememberLauncherForActivityResult in the workbench need the Activity's
            // registry: without it composition throws "No ActivityResultRegistryOwner was provided"
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.activity.compose.LocalActivityResultRegistryOwner provides owner,
            ) {
                content(display)
            }
        }
        // The IME overlays this window rather than resizing it (a dialog-style window ignores adjustResize), so its
        // height is measured here and handed to the workbench, which shrinks itself by that much.
        view.viewTreeObserver.addOnGlobalLayoutListener {
            val frame = android.graphics.Rect()
            view.getWindowVisibleDisplayFrame(frame)
            val hidden = (view.height - frame.bottom).coerceAtLeast(0)
            DualWorkbenchState.imeHeightPx.value = if (hidden > view.height / 6) hidden else 0
        }
        setContentView(view)
    }

    override fun onBackPressed() {
        // true: a panel closed. false: nothing open - swallowed on purpose, the workbench stays (the chat on the upper
        // screen would otherwise lose its composer until the display is re-attached).
        DualWorkbenchState.onBack?.invoke()
    }
}
