package com.example.ui.patient

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.DiabetesClinicalEngine
import com.example.model.AttachmentStorageMode
import com.example.model.EducationAttachment
import com.example.model.EducationMaterial
import com.example.model.PatientProfile
import com.example.model.ResolvedAttachmentBytes
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SyncStatusPill
import com.example.viewmodel.UiState
import kotlinx.coroutines.launch
import java.io.File
import java.nio.charset.StandardCharsets

@Composable
fun EducationCornerTab(
    patientProfile: PatientProfile?,
    materialsState: UiState<List<EducationMaterial>>,
    loadingAttachmentKey: String?,
    onLoadAttachment: (materialId: String, attachment: EducationAttachment, onLoaded: (ResolvedAttachmentBytes) -> Unit) -> Unit,
    onInfoMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("Semua") }
    var activeMaterial by remember { mutableStateOf<EducationMaterial?>(null) }
    var previewMedia by remember { mutableStateOf<ResolvedAttachmentBytes?>(null) }

    fun handleAttachmentClick(materialId: String, attachment: EducationAttachment) {
        when (attachment.storageMode) {
            AttachmentStorageMode.LINK -> {
                EducationMediaHelper.openExternalLinkSafely(context, attachment.url)
                    .onFailure { err ->
                        onInfoMessage(err.message ?: "Gagal membuka tautan materi.")
                    }
            }

            AttachmentStorageMode.FIRESTORE_INLINE,
            AttachmentStorageMode.FIRESTORE_CHUNKS -> {
                onLoadAttachment(materialId, attachment) { resolved ->
                    val canPreviewInApp = attachment.isImage() || attachment.isPdf() || attachment.isText()
                    if (canPreviewInApp) {
                        previewMedia = resolved
                    } else {
                        scope.launch {
                            try {
                                val file = EducationMediaHelper.writeAttachmentToConfinedCache(
                                    context = context,
                                    fileName = resolved.fileName,
                                    bytes = resolved.bytes
                                )
                                EducationMediaHelper.openCachedFileExternally(context, file, resolved.mimeType)
                                    .onFailure { err ->
                                        onInfoMessage(err.message ?: "Gagal membuka file lampiran.")
                                    }
                            } catch (e: Exception) {
                                onInfoMessage(e.message ?: "Gagal menyiapkan file lampiran.")
                            }
                        }
                    }
                }
            }
        }
    }

    when (materialsState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text("Memuat materi Pojok Edukasi...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    icon = Icons.Filled.MenuBook,
                    title = "Gagal Memuat Pojok Edukasi",
                    description = materialsState.message
                )
            }
        }

        is UiState.Success -> {
            val allMaterials = materialsState.data
            val categories = remember(allMaterials) {
                listOf("Semua") + allMaterials.map { it.category.trim() }.filter { it.isNotBlank() }.distinct().sorted()
            }
            val effectiveCategory = if (selectedCategory in categories) selectedCategory else "Semua"

            val filteredMaterials = remember(allMaterials, searchQuery, effectiveCategory) {
                val query = searchQuery.trim().lowercase()
                allMaterials.filter { mat ->
                    val matchesCategory = effectiveCategory == "Semua" ||
                        mat.category.equals(effectiveCategory, ignoreCase = true)
                    val matchesSearch = query.isBlank() ||
                        mat.title.lowercase().contains(query) ||
                        mat.summary.lowercase().contains(query) ||
                        mat.content.lowercase().contains(query) ||
                        mat.category.lowercase().contains(query)
                    matchesCategory && matchesSearch
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("education_materials_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header banner
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Pojok Edukasi Diabetes",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                SyncStatusPill(label = "${allMaterials.size} Materi")
                            }
                            Text(
                                text = patientProfile?.diagnosisType()?.displayLabel?.let {
                                    "Dipersonalisasi untuk: $it"
                                } ?: "Materi edukasi terbitan Petugas Kesehatan standar WHO & Kemenkes RI",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                            )
                        }
                    }
                }

                // Search bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari materi diet, insulin, olahraga...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Hapus pencarian")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("education_search_input")
                    )
                }

                // Category chips
                if (categories.size > 1) {
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(categories) { category ->
                                FilterChip(
                                    selected = effectiveCategory == category,
                                    onClick = { selectedCategory = category },
                                    label = { Text(category) },
                                    modifier = Modifier.testTag("edu_cat_$category")
                                )
                            }
                        }
                    }
                }

                if (filteredMaterials.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.MenuBook,
                            title = if (allMaterials.isEmpty()) {
                                "Belum Ada Materi Edukasi Diterbitkan"
                            } else {
                                "Materi Tidak Ditemukan"
                            },
                            description = if (allMaterials.isEmpty()) {
                                "Materi edukasi yang diterbitkan oleh Petugas Kesehatan untuk jenis diabetes Anda akan tampil otomatis di sini."
                            } else {
                                "Coba ubah kata kunci pencarian atau pilih kategori Semua."
                            }
                        )
                    }
                } else {
                    items(filteredMaterials, key = { it.id }) { material ->
                        EducationMaterialCard(
                            material = material,
                            loadingAttachmentKey = loadingAttachmentKey,
                            onOpenDetail = { activeMaterial = material },
                            onAttachmentClick = { att -> handleAttachmentClick(material.id, att) }
                        )
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }

    // Material Detail Dialog
    activeMaterial?.let { material ->
        EducationMaterialDetailDialog(
            material = material,
            loadingAttachmentKey = loadingAttachmentKey,
            onDismiss = { activeMaterial = null },
            onAttachmentClick = { att -> handleAttachmentClick(material.id, att) }
        )
    }

    // In-App Media Preview Dialog (Images, PDFs, Text)
    previewMedia?.let { media ->
        InAppAttachmentPreviewDialog(
            media = media,
            onDismiss = { previewMedia = null },
            onOpenExternal = {
                scope.launch {
                    try {
                        val file = EducationMediaHelper.writeAttachmentToConfinedCache(
                            context = context,
                            fileName = media.fileName,
                            bytes = media.bytes
                        )
                        EducationMediaHelper.openCachedFileExternally(context, file, media.mimeType)
                            .onFailure { err ->
                                onInfoMessage(err.message ?: "Gagal membuka di aplikasi eksternal.")
                            }
                    } catch (e: Exception) {
                        onInfoMessage(e.message ?: "Gagal menyimpan file sementara.")
                    }
                }
            }
        )
    }
}

@Composable
private fun EducationMaterialCard(
    material: EducationMaterial,
    loadingAttachmentKey: String?,
    onOpenDetail: () -> Unit,
    onAttachmentClick: (EducationAttachment) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail)
            .testTag("education_card_${material.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = material.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = material.targetDmDisplayLabel(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = material.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            val previewText = material.summary.ifBlank { material.content }
            if (previewText.isNotBlank()) {
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (material.attachments.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Lampiran Materi (${material.attachments.size} file)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    material.attachments.take(3).forEach { att ->
                        val attKey = "${material.id}::${att.attachmentId.ifBlank { att.fileName }}"
                        AttachmentItemRow(
                            attachment = att,
                            isLoading = loadingAttachmentKey == attKey,
                            onClick = { onAttachmentClick(att) }
                        )
                    }
                    if (material.attachments.size > 3) {
                        Text(
                            text = "+${material.attachments.size - 3} lampiran lainnya — ketuk untuk melihat semua",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val meta = buildList {
                    if (material.authorName.isNotBlank()) add(material.authorName)
                    if (material.updatedAtMillis > 0L) {
                        add(DiabetesClinicalEngine.formatDateTimeIndonesian(material.updatedAtMillis))
                    }
                }.joinToString(" • ")
                Text(
                    text = meta.ifBlank { "Pojok Edukasi Cerdas Dabetes" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Baca Materi →",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun AttachmentItemRow(
    attachment: EducationAttachment,
    isLoading: Boolean,
    onClick: () -> Unit
) {
    val icon: ImageVector = when {
        attachment.storageMode == AttachmentStorageMode.LINK -> Icons.Filled.Link
        attachment.isPdf() -> Icons.Filled.PictureAsPdf
        attachment.isImage() -> Icons.Filled.Image
        attachment.isVideo() -> Icons.Filled.PlayCircle
        attachment.isAudio() -> Icons.Filled.Audiotrack
        attachment.isText() -> Icons.Filled.Description
        else -> Icons.Filled.AttachFile
    }

    val subtitleParts = buildList {
        add(attachment.storageMode.displayLabel)
        val sizeStr = EducationMediaHelper.formatFileSize(attachment.sizeBytes)
        if (sizeStr.isNotBlank()) add(sizeStr)
        if (attachment.storageMode == AttachmentStorageMode.FIRESTORE_CHUNKS && attachment.chunkCount != null) {
            add("${attachment.chunkCount} bagian")
        }
    }.joinToString(" • ")

    Surface(
        onClick = { if (!isLoading) onClick() },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("attachment_row_${attachment.attachmentId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isLoading) "Mengunduh & menyusun file..." else subtitleParts,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Buka lampiran ${attachment.fileName}",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun EducationMaterialDetailDialog(
    material: EducationMaterial,
    loadingAttachmentKey: String?,
    onDismiss: () -> Unit,
    onAttachmentClick: (EducationAttachment) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${material.category} • ${material.targetDmDisplayLabel()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = material.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Tutup materi")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (material.summary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        ) {
                            Text(
                                text = material.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            )
                        }
                    }

                    if (material.content.isNotBlank()) {
                        Text(
                            text = material.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (material.attachments.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Daftar Lampiran (${material.attachments.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            material.attachments.forEach { att ->
                                val attKey = "${material.id}::${att.attachmentId.ifBlank { att.fileName }}"
                                AttachmentItemRow(
                                    attachment = att,
                                    isLoading = loadingAttachmentKey == attKey,
                                    onClick = { onAttachmentClick(att) }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Tutup")
                    }
                }
            }
        }
    }
}

@Composable
private fun InAppAttachmentPreviewDialog(
    media: ResolvedAttachmentBytes,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit
) {
    val context = LocalContext.current
    val isImage = media.mimeType.startsWith("image/", ignoreCase = true) ||
        media.fileName.endsWith(".jpg", true) ||
        media.fileName.endsWith(".jpeg", true) ||
        media.fileName.endsWith(".png", true) ||
        media.fileName.endsWith(".webp", true)
    val isPdf = media.mimeType.equals("application/pdf", ignoreCase = true) ||
        media.fileName.endsWith(".pdf", true)
    val isText = media.mimeType.startsWith("text/", ignoreCase = true) ||
        media.fileName.endsWith(".txt", true) ||
        media.fileName.endsWith(".md", true)

    var decodedBitmap by remember(media.attachmentKey) { mutableStateOf<Bitmap?>(null) }
    var pdfPages by remember(media.attachmentKey) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var previewError by remember(media.attachmentKey) { mutableStateOf<String?>(null) }
    var isDecoding by remember(media.attachmentKey) { mutableStateOf(true) }

    LaunchedEffect(media.attachmentKey) {
        isDecoding = true
        previewError = null
        try {
            when {
                isImage -> {
                    val bmp = EducationMediaHelper.decodeSampledBitmap(media.bytes)
                    if (bmp == null) previewError = "Gambar tidak dapat ditampilkan."
                    decodedBitmap = bmp
                }

                isPdf -> {
                    val file: File = EducationMediaHelper.writeAttachmentToConfinedCache(
                        context = context,
                        fileName = media.fileName,
                        bytes = media.bytes
                    )
                    EducationMediaHelper.renderPdfPages(file).fold(
                        onSuccess = { pages ->
                            if (pages.isEmpty()) previewError = "Dokumen PDF tidak memiliki halaman."
                            pdfPages = pages
                        },
                        onFailure = { err ->
                            previewError = err.message ?: "Gagal merender dokumen PDF."
                        }
                    )
                }

                isText -> {
                    // Rendered directly below
                }
            }
        } catch (e: Exception) {
            previewError = e.message ?: "Gagal memuat pratinjau media."
        } finally {
            isDecoding = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = media.fileName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${media.mimeType} • ${EducationMediaHelper.formatFileSize(media.bytes.size.toLong())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Tutup pratinjau")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isDecoding -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator()
                                Text("Menyiapkan pratinjau file...", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        previewError != null -> {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = previewError.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                OutlinedButton(onClick = onOpenExternal) {
                                    Text("Buka dengan Aplikasi Lain")
                                }
                            }
                        }

                        isImage && decodedBitmap != null -> {
                            Image(
                                bitmap = decodedBitmap!!.asImageBitmap(),
                                contentDescription = media.fileName,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                contentScale = ContentScale.Fit
                            )
                        }

                        isPdf && pdfPages.isNotEmpty() -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(pdfPages.indices.toList()) { idx ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                                    ) {
                                        Column {
                                            Image(
                                                bitmap = pdfPages[idx].asImageBitmap(),
                                                contentDescription = "Halaman ${idx + 1}",
                                                modifier = Modifier.fillMaxWidth(),
                                                contentScale = ContentScale.FillWidth
                                            )
                                            Text(
                                                text = "Halaman ${idx + 1} dari ${pdfPages.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        isText -> {
                            val textBody = remember(media.attachmentKey) {
                                String(media.bytes, StandardCharsets.UTF_8)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = textBody,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                ) {
                    OutlinedButton(
                        onClick = onOpenExternal,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Buka Eksternal")
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Selesai")
                    }
                }
            }
        }
    }
}
