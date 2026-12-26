package com.vstechlabs.crewroof.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.data.Pictures
import com.vstechlabs.crewroof.logic.Book
import com.vstechlabs.crewroof.logic.Photo
import com.vstechlabs.crewroof.logic.Shop
import kotlinx.coroutines.launch

private const val AT_ONCE = 30

/** Photos of finished work, by kind, to show and send to new clients. */
@Composable
fun GalleryScreen(app: App, shop: Shop, modifier: Modifier, onBack: (() -> Unit)?) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val settings by app.prefs.settings.collectAsStateWithLifecycle()
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var view by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(arrayListOf<Uri>()) }
    var busy by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(PickMultipleVisualMedia(AT_ONCE)) { if (it.isNotEmpty()) adding = ArrayList(it.take(AT_ONCE)) }

    if (adding.isNotEmpty()) {
        AddPhotos(app, shop, adding, kind, modifier) { saved -> adding = arrayListOf(); if (saved != null) { kind = saved; query = "" } }
        return
    }
    val seen = shop.photos.find { it.file == view }
    if (seen != null) { PhotoScreen(app, shop, seen, modifier) { view = null }; return }

    fun flip(p: Photo) { chosen = ArrayList(if (p.file in chosen) chosen - p.file else if (chosen.size < AT_ONCE) chosen + p.file else chosen) }
    BackHandler(chosen.isNotEmpty()) { chosen = arrayListOf() }
    val photos = remember(shop.photos, kind, query) { Book.find(shop.photos, kind, query) }

    Column(modifier) {
        TabTitle(stringResource(R.string.gallery), stringResource(R.string.add_photos), onBack) { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
        if (shop.photos.isEmpty()) { Empty(stringResource(R.string.no_photos)); return@Column }
        Field(stringResource(R.string.search), query, Modifier.fillMaxWidth().padding(horizontal = 16.dp), last = true) { query = it }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.all), kind == null) { kind = null }
            (shop.works + shop.photos.map { it.work }).distinct().forEach { w -> val n = shop.photos.count { it.work == w }; if (n > 0) Pill(word(w) + " $n", kind == w) { kind = w } }
        }
        if (photos.isEmpty()) Empty(stringResource(R.string.nothing_found))
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(photos, key = { it.file }) { p -> Card(p, chosen.indexOf(p.file), { if (chosen.isEmpty()) view = p.file else flip(p) }) { flip(p) } }
        }
        if (chosen.isNotEmpty()) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
                val stamp = listOf(shop.name, shop.phone).filter { it.isNotEmpty() }
                if (stamp.isNotEmpty()) StampSwitch(settings.stamp) { v -> app.prefs.update { it.copy(stamp = v) } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(Ic.CLOSE, stringResource(R.string.cancel), MaterialTheme.colorScheme.primaryContainer) { chosen = arrayListOf() }
                    RoundButton(Ic.BIN, stringResource(R.string.delete), MaterialTheme.colorScheme.primaryContainer) { sure = true }
                    MainButton(stringResource(R.string.share_n, chosen.size), Modifier.weight(1f), !busy) {
                        busy = true
                        scope.launch {
                            if (!Pictures.share(ctx, chosen, if (settings.stamp) stamp else emptyList())) Toast.makeText(ctx, R.string.share_failed, Toast.LENGTH_LONG).show()
                            busy = false
                        }
                    }
                }
                PrivacyNote(R.string.photos_private)
            }
        }
    }
    if (sure) Sure(stringResource(R.string.delete_photos, chosen.size), stringResource(R.string.delete_photos_note), stringResource(R.string.delete), { sure = false }) {
        val gone = chosen.toSet(); chosen = arrayListOf()
        app.store.update { s -> s.copy(photos = s.photos.filter { it.file !in gone }) }; Pictures.delete(ctx, gone)
    }
}

@Composable
private fun StampSwitch(on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(R.string.stamp), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    Switch(on, null)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Card(p: Photo, place: Int, onOpen: () -> Unit, onFlip: () -> Unit) {
    val title = p.title.ifEmpty { word(p.work) }
    Surface(
        Modifier.clip(RoundedCornerShape(18.dp)).combinedClickable(onLongClick = onFlip, onClick = onOpen).border(3.dp, if (place >= 0) MaterialTheme.colorScheme.tertiary else Color.Transparent, RoundedCornerShape(18.dp)),
        RoundedCornerShape(18.dp), MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column {
            Box {
                Picture(p.file, false, title, Modifier.fillMaxWidth().aspectRatio(1.15f), ContentScale.Crop)
                val pickIt = stringResource(R.string.choose_photo, title)
                Box(Modifier.align(Alignment.TopEnd).size(48.dp).toggleable(place >= 0, role = Role.Checkbox) { onFlip() }.semantics { contentDescription = pickIt }, Alignment.Center) {
                    Box(Modifier.size(26.dp).background(if (place >= 0) MaterialTheme.colorScheme.tertiary else Color(0x66000000), CircleShape).border(2.dp, Color.White, CircleShape), Alignment.Center) {
                        if (place >= 0) Text("${place + 1}", color = MaterialTheme.colorScheme.onTertiary, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Text(title, Modifier.padding(horizontal = 12.dp, vertical = 9.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Picture(file: String, large: Boolean, name: String, modifier: Modifier, scale: ContentScale) {
    val ctx = LocalContext.current
    val b by produceState(Pictures.cached(file), file, large) { value = (if (large) Pictures.large(ctx, file) else Pictures.thumb(ctx, file)) ?: value }
    val shown = b
    if (shown == null) Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) else Image(remember(shown) { shown.asImageBitmap() }, name, modifier, contentScale = scale)
}

/** What the picked photos show, asked once for all of them. */
@Composable
private fun AddPhotos(app: App, shop: Shop, uris: List<Uri>, first: String?, modifier: Modifier, onDone: (String?) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var work by rememberSaveable { mutableStateOf(first ?: shop.works.first()) }
    var title by rememberSaveable { mutableStateOf("") }
    var at by remember { mutableStateOf<Int?>(null) }
    val today = currentDay().toEpochDay()
    BackHandler { if (at == null) onDone(null) }
    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(R.string.add_n_photos, uris.size), onBack = { if (at == null) onDone(null) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Text(stringResource(R.string.work), style = MaterialTheme.typography.titleSmall)
                Choices(Book.choices(shop.works, first).map { it to word(it) }, work) { work = it }
                Field(stringResource(R.string.photo_title), title, last = true, hint = stringResource(R.string.photo_title_hint)) { title = it }
            }
            PrivacyNote(R.string.photos_copied, Modifier.padding(horizontal = 24.dp))
        }
        val n = at
        if (n != null) Row(Modifier.padding(24.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(28.dp)); Text(stringResource(R.string.adding, n + 1, uris.size)) }
        else MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            at = 0
            scope.launch {
                var bad = 0
                uris.forEachIndexed { i, u ->
                    at = i
                    // Saved one by one, so closing the app halfway keeps what is done.
                    val f = Pictures.add(ctx, u)
                    if (f == null) bad++ else app.store.update { it.copy(photos = it.photos + Photo(f, work, title.trim(), today)) }
                }
                if (bad > 0) Toast.makeText(ctx, ctx.getString(R.string.photos_bad, bad), Toast.LENGTH_LONG).show()
                onDone(work)
            }
        }
    }
}

/** One photo as large as the screen, with its words. */
@Composable
private fun PhotoScreen(app: App, shop: Shop, p: Photo, modifier: Modifier, onBack: () -> Unit) {
    var edit by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable(p.file) { mutableStateOf(p.title) }
    var work by rememberSaveable(p.file) { mutableStateOf(p.work) }
    val back = { if (edit) edit = false else onBack() }
    BackHandler(onBack = back)
    Column(modifier.imePadding()) {
        ScreenTitle(p.title.ifEmpty { word(p.work) }, word(p.work), back) { if (!edit) RoundButton(Ic.EDIT, stringResource(R.string.edit)) { edit = true } }
        if (edit) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Panel {
                    Choices(Book.choices(shop.works, p.work).map { it to word(it) }, work) { work = it }
                    Field(stringResource(R.string.photo_title), title, last = true, hint = stringResource(R.string.photo_title_hint)) { title = it }
                }
            }
            MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                app.store.update { s -> s.copy(photos = s.photos.map { if (it.file == p.file) it.copy(title = title.trim(), work = work) else it }) }; edit = false
            }
        } else Picture(p.file, true, p.title, Modifier.fillMaxSize().padding(16.dp).clip(RoundedCornerShape(16.dp)), ContentScale.Fit)
    }
}
