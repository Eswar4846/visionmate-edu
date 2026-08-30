package com.visionmate.edu.ui.home

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.visionmate.edu.R
import com.visionmate.edu.ocr.DeviceImage
import com.visionmate.edu.ocr.MediaStoreImages
import com.visionmate.edu.ui.theme.VisionMateGold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DeviceGalleryScreen(
    images: List<DeviceImage>,
    loading: Boolean,
    onImageSelected: (DeviceImage) -> Unit,
    onChooseAnyFile: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text(
                text = stringResource(R.string.device_gallery_title),
                style = MaterialTheme.typography.headlineSmall,
                color = VisionMateGold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(R.string.device_gallery_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
            )
            OutlinedButton(
                onClick = onChooseAnyFile,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                border = BorderStroke(2.dp, VisionMateGold)
            ) {
                Text(
                    text = stringResource(R.string.choose_any_file_button),
                    style = MaterialTheme.typography.labelLarge,
                    color = VisionMateGold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                border = BorderStroke(2.dp, VisionMateGold)
            ) {
                Text(
                    text = stringResource(R.string.device_gallery_close),
                    style = MaterialTheme.typography.labelLarge,
                    color = VisionMateGold
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            when {
                loading -> Text(
                    text = stringResource(R.string.device_gallery_loading),
                    style = MaterialTheme.typography.bodyLarge
                )
                images.isEmpty() -> Text(
                    text = stringResource(R.string.device_gallery_empty),
                    style = MaterialTheme.typography.bodyLarge
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(images, key = { it.id }) { image ->
                        GalleryThumb(
                            image = image,
                            onClick = { onImageSelected(image) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryThumb(
    image: DeviceImage,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var bitmap by remember(image.uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(image.uri) {
        bitmap = withContext(Dispatchers.IO) {
            MediaStoreImages.thumbnail(context, image)
        }
    }
    val description = stringResource(R.string.device_gallery_item, image.name)
    val thumb = bitmap
    if (thumb != null) {
        Image(
            bitmap = thumb.asImageBitmap(),
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .aspectRatio(1f)
                .clickable(onClick = onClick, role = Role.Button)
                .semantics { contentDescription = description }
        )
    } else {
        Text(
            text = image.name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .aspectRatio(1f)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(8.dp)
                .semantics { contentDescription = description }
                .clickable(onClick = onClick)
        )
    }
}
