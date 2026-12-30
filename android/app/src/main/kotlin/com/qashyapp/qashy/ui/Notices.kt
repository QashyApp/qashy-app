package com.qashyapp.qashy.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.rounded
import java.lang.ref.WeakReference
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val NOTICE_MILLIS = 7_000L

/**
 * How long a notice stays, given whether it has something to tap. Set at start-up, to follow the phone's
 * "Time to take action" setting.
 */
var noticeMillis: (plain: Long, tappable: Boolean) -> Long = { plain, _ -> plain }

private var said = 0L

/** Whoever spoke last, whose notice is the one on screen. */
private var speaker = WeakReference<Notices>(null)

/**
 * The line at the bottom after something happened, sometimes with a way back. [about] is the ids of
 * the records that [undo] would delete or put back as they were.
 */
class Notice(
    @StringRes val text: Int,
    vararg val args: String,
    val about: Set<String> = emptySet(),
    val undo: (suspend () -> Unit)? = null,
)

/** Takes down the notice about a record that has been edited since: its Undo would lose the edit. */
fun dropNotice(id: String) {
    speaker.get()?.takeIf { id in it.current?.about.orEmpty() }?.clear()
}

/** One notice at a time, for a few seconds. [onClosed] runs once its way back has gone. */
class Notices(private val scope: CoroutineScope, private val onClosed: suspend () -> Unit) {
    var current by mutableStateOf<Notice?>(null)
        private set
    private var job: Job? = null

    /** Grows with each notice, whoever shows it, so that the newest can be told. */
    var stamp by mutableLongStateOf(0L)
        private set

    fun show(notice: Notice) {
        val replaced = current != null
        job?.cancel()
        current = notice
        speaker = WeakReference(this)
        stamp = ++said
        if (replaced) closed()
        job = scope.launch {
            delay(noticeMillis(NOTICE_MILLIS, notice.undo != null))
            if (current === notice) {
                current = null
                closed()
            }
        }
    }

    fun undo() {
        val undo = current?.undo ?: return
        job?.cancel()
        current = null
        scope.launch {
            try {
                undo()
                closed()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                show(Notice(R.string.failed))
            }
        }
    }

    fun clear() {
        job?.cancel()
        if (current != null) {
            current = null
            closed()
        }
    }

    /** Cleans up only while no offered Undo can still need what it removes. */
    private fun closed() {
        scope.launch { if (current?.undo == null) onClosed() }
    }
}

/**
 * Runs a change to the records. A write that fails is said rather than taking the app down, unless
 * the records have been locked away in the meantime.
 */
fun CoroutineScope.write(ledger: Ledger, notices: Notices, change: suspend CoroutineScope.() -> Unit) = launch {
    try {
        change()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        if (ledger.isOpen) notices.show(Notice(R.string.failed))
    }
}

/** Slides the current notice up from the bottom. */
@Composable
fun NoticeBar(
    notices: Notices,
    modifier: Modifier = Modifier,
    /** What the screens have drawn, for glass to look through. Null under Flat. */
    behind: Backdrop? = null,
) {
    val notice = notices.current
    AnimatedVisibility(
        visible = notice != null,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        // The last one stays while it slides away.
        var last by remember { mutableStateOf(notice) }
        if (notice != null) last = notice
        last?.let { Toast(it, notices::undo, behind) }
    }
}

@Composable
private fun Toast(notice: Notice, onUndo: () -> Unit, behind: Backdrop?) {
    val glass = Qashy.glass
    val shape = rounded(18.dp)
    val surface = if (glass != null && behind != null) {
        // Frosted more than the bar, so that the words stand clear.
        Modifier.frosted(behind, glass, { shape }, tint = Qashy.colors.sheet.copy(alpha = 0.72f), bend = 22.dp, edge = 18.dp, deep = false, blur = 26.dp)
    } else {
        Modifier.background(Qashy.colors.ink, shape)
    }
    val ink = if (glass != null && behind != null) Qashy.colors.ink else Qashy.colors.background
    Row(
        Modifier
            .fillMaxWidth()
            .then(surface)
            .heightIn(min = 52.dp)
            .padding(start = 16.dp, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(notice.text, *notice.args),
            Modifier.weight(1f),
            color = ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (notice.undo == null) return@Row
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clip(rounded(14.dp))
                .clickable(role = Role.Button, onClick = onUndo)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.undo),
                color = ink,
                fontWeight = FontWeight.ExtraBold,
                textDecoration = TextDecoration.Underline,
            )
        }
    }
}
