package com.qashyapp.qashy.logo

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.qashyapp.qashy.ui.BottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.Aside
import com.qashyapp.qashy.ui.Problem
import com.qashyapp.qashy.ui.Segmented
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.SheetField
import com.qashyapp.qashy.ui.SheetTitle
import com.qashyapp.qashy.ui.fadedEdges
import com.qashyapp.qashy.ui.rememberSheetCloser
import kotlinx.coroutines.launch

private enum class Source { Icons, Brands }

/** Shown before anything is typed, ahead of the whole alphabet. */
private val POPULAR = listOf(
    "netflix", "spotify", "youtube", "youtubemusic", "applemusic", "icloud", "googledrive", "amazon",
    "amazonprimevideo", "disney", "playstation", "xbox", "steam", "nintendoswitch", "epicgames", "twitch",
    "discord", "claude", "anthropic", "openai", "githubcopilot", "github", "google", "apple", "microsoft",
    "paypal", "wolt", "uber", "airbnb", "bookingdotcom", "aliexpress", "ebay", "whatsapp", "telegram",
    "instagram", "facebook", "tiktok", "notion", "figma", "adobe", "dropbox", "zoom", "slack", "duolingo",
    "strava", "nordvpn", "1password", "bitwarden", "crunchyroll", "audible", "canva", "hbo",
)

/**
 * Picks a category icon, a bundled logo or a picture of the user's own. [onNone] is offered only
 * where having no logo makes sense.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogoPicker(
    onPick: (String) -> Unit,
    onPicture: (PickedImage) -> Unit,
    onNone: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val art = LocalArt.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by rememberSaveable { mutableStateOf(Source.Brands) }
    val field = rememberTextFieldState()
    val query = field.text.toString()
    var unreadable by remember { mutableStateOf(false) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheet)

    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val picked = PickedImage.from(context, uri)
            if (picked == null) {
                unreadable = true
            } else {
                art.preview(picked.id, picked.bytes)
                close { onPicture(picked) }
            }
        }
    }

    BottomSheet(onDismiss, sheet) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // While typing, what is found needs the room more than the rest does.
            val typing = WindowInsets.isImeVisible
            Aside(!typing) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SheetTitle(stringResource(R.string.picker_title), size = 18.sp)
                    Segmented(
                        options = Source.entries,
                        selected = source,
                        label = { stringResource(if (it == Source.Icons) R.string.picker_icons else R.string.picker_brands) },
                        onSelect = { source = it },
                    )
                }
            }
            if (source == Source.Brands) {
                SheetField(field, stringResource(R.string.search))
            }
            val grid = Modifier.weight(1f).fillMaxWidth()
            if (source == Source.Icons) {
                val state = rememberLazyGridState()
                LazyVerticalGrid(
                    GridCells.Fixed(4),
                    grid.fadedEdges(state, Qashy.colors.sheet),
                    state = state,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(CategoryIcons.paths.keys.toList()) { name ->
                        val id = "icon:$name"
                        Choice(id, CategoryIcons.spoken(name), showName = false) { close { onPick(id) } }
                    }
                }
            } else {
                val found by produceState<List<LogoEntry>?>(null, query) {
                    if (query.isNotBlank()) kotlinx.coroutines.delay(200)
                    val all = art.library.search(query)
                    value = if (query.isBlank()) POPULAR.mapNotNull { art.library.entry(it) } + all else all
                }
                val state = rememberLazyGridState()
                LaunchedEffect(query) { state.scrollToItem(0) }
                if (found?.isEmpty() == true) {
                    Text(stringResource(R.string.search_none), grid, color = Qashy.colors.muted, textAlign = TextAlign.Center)
                } else {
                    LazyVerticalGrid(
                        GridCells.Fixed(4),
                        grid.fadedEdges(state, Qashy.colors.sheet),
                        state = state,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(found.orEmpty(), key = { it.key }) { entry ->
                            Choice("logo:${entry.key}", entry.title, showName = true) {
                                close { onPick("logo:${entry.key}") }
                            }
                        }
                    }
                }
            }
            if (unreadable) {
                Problem(stringResource(R.string.picture_failed))
            }
            Aside(!typing) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onNone != null) {
                        SheetButton(stringResource(R.string.no_logo), { close(onNone) }, Modifier.weight(1f))
                    }
                    SheetButton(
                        stringResource(R.string.own_image),
                        onClick = {
                            unreadable = false
                            photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun Choice(id: String, name: String, showName: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (showName) Modifier else Modifier.semantics { contentDescription = name }),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LogoTile(id, name, 60.dp)
        if (showName) {
            Text(name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
