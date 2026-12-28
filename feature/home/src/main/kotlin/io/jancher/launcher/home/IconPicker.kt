package io.jancher.launcher.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.jancher.launcher.designsystem.IosCheck
import io.jancher.launcher.designsystem.IosRow
import io.jancher.launcher.designsystem.IosType
import io.jancher.launcher.designsystem.LocalIos
import io.jancher.launcher.designsystem.iosPress
import io.jancher.launcher.model.CustomIcon
import io.jancher.launcher.platform.IconPack

/** Своя иконка одного приложения: как у всех, родная или картинка из пака. */
@Composable
internal fun IconPicker(current: String?, onBack: () -> Unit, onPick: (CustomIcon?) -> Unit) {
    val ios = LocalIos.current
    val cache = LocalIconCache.current
    val packs by produceState<List<IconPack>?>(null) { value = cache.packs.installed() }
    var open by remember { mutableStateOf<IconPack?>(null) }

    Column {
        Column(Modifier.clip(RoundedCornerShape(14.dp)).background(ios.cell)) {
            IosRow("‹ " + stringResource(R.string.back), titleColor = ios.tint, last = open != null) {
                if (open != null) open = null else onBack()
            }
            if (open == null) {
                IosRow(stringResource(R.string.icon_default), trailing = { IosCheck(current == null) }) { onPick(null) }
                IosRow(
                    stringResource(R.string.icon_original),
                    last = packs.isNullOrEmpty(),
                    trailing = { IosCheck(current == CustomIcon.Original.asString()) },
                ) { onPick(CustomIcon.Original) }
                packs?.forEachIndexed { i, pack ->
                    IosRow(pack.label, chevron = true, last = i == packs!!.lastIndex) { open = pack }
                }
            }
        }
        if (packs?.isEmpty() == true) {
            Text(
                stringResource(R.string.icon_no_packs),
                style = IosType.footnote,
                color = ios.secondaryLabel,
                modifier = Modifier.padding(16.dp),
            )
        }
        open?.let { pack -> PackGrid(pack.packageName) { onPick(CustomIcon.FromPack(pack.packageName, it)) } }
    }
}

@Composable
private fun PackGrid(pack: String, onPick: (String) -> Unit) {
    val ios = LocalIos.current
    val cache = LocalIconCache.current
    val names by produceState(emptyList<String>(), pack) { value = cache.packs.drawables(pack) }
    var query by remember(pack) { mutableStateOf("") }
    val shown = remember(names, query) {
        val q = query.trim().lowercase().replace(' ', '_')
        if (q.isEmpty()) names else names.filter { q in it }
    }
    Box(Modifier.padding(vertical = 10.dp).clip(RoundedCornerShape(10.dp)).background(ios.fill)) {
        IosTextField(
            initial = "",
            key = pack,
            placeholder = stringResource(R.string.icon_search),
            onChange = { query = it },
        )
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(60.dp),
        modifier = Modifier.fillMaxWidth().height(330.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(shown, key = { it }) { name ->
            val image by produceState<ImageBitmap?>(null, name) { value = cache.preview(pack, name)?.asImageBitmap() }
            Box(
                Modifier
                    .size(60.dp)
                    .iosPress { onPick(name) }
                    .semantics { contentDescription = name.replace('_', ' ') },
                contentAlignment = Alignment.Center,
            ) { image?.let { Image(it, contentDescription = null, modifier = Modifier.size(46.dp)) } }
        }
    }
}
