package com.haircutstream.app.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.haircutstream.app.data.model.AccountConfig
import com.haircutstream.app.data.model.ChannelSlot
import com.haircutstream.app.data.model.DriveFolder
import com.haircutstream.app.ui.MainUiState
import com.haircutstream.app.ui.components.ChannelAvatar
import com.haircutstream.app.ui.theme.YtBackground
import com.haircutstream.app.ui.theme.YtRed
import com.haircutstream.app.ui.theme.YtSurface
import com.haircutstream.app.ui.theme.YtSurfaceVariant
import com.haircutstream.app.ui.theme.YtTextPrimary
import com.haircutstream.app.ui.theme.YtTextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onLaunchSignIn: suspend () -> android.content.Intent,
    onAccountSignedIn: (ChannelSlot, String) -> Unit,
    onSaveChannelConfig: (ChannelSlot, String, String, String) -> Unit,
    onSaveYoutubeApiKey: (String) -> Unit,
    onClearThumbnailCache: () -> Unit,
    onLoadFolders: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var pendingSlot by remember { mutableStateOf<ChannelSlot?>(null) }
    var signInError by remember { mutableStateOf<String?>(null) }
    var folderPickerSlot by remember { mutableStateOf<ChannelSlot?>(null) }

    val signInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val slot = pendingSlot ?: return@rememberLauncherForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            runCatching {
                val account = task.result
                val email = account.email
                if (!email.isNullOrBlank()) {
                    onAccountSignedIn(slot, email)
                    signInError = null
                } else {
                    signInError = "Could not read email from selected Google account."
                }
            }.onFailure { err ->
                signInError = err.localizedMessage ?: "Google Sign-In failed"
            }
        }
    }

    var youtubeKeyInput by remember(uiState.youtubeApiKey) {
        mutableStateOf(uiState.youtubeApiKey)
    }

    Scaffold(
        containerColor = YtBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = YtBackground,
                    titleContentColor = YtTextPrimary
                ),
                title = { Text("Accounts & Setup", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = YtTextPrimary
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (signInError != null) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF3A1616))) {
                    Text(
                        text = signInError!!,
                        color = Color(0xFFFFB4AB),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            ChannelSlot.entries.forEach { slot ->
                val config = uiState.configs[slot] ?: AccountConfig(slot)
                ChannelAccountCard(
                    config = config,
                    onSignInClick = {
                        pendingSlot = slot
                        scope.launch {
                            val intent = onLaunchSignIn()
                            signInLauncher.launch(intent)
                        }
                    },
                    onBrowseFoldersClick = {
                        folderPickerSlot = slot
                        onLoadFolders(config.accountEmail)
                    },
                    onSave = { folderId, folderName, ytChannelId ->
                        onSaveChannelConfig(slot, folderId, folderName, ytChannelId)
                    }
                )
            }

            // YouTube Data API v3 Card
            Card(
                colors = CardDefaults.cardColors(containerColor = YtSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = YtRed
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "YouTube Data API v3",
                            color = YtTextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Used to match uploaded Drive video titles to their official YouTube thumbnails. Resolved thumbnails are cached locally.",
                        color = YtTextSecondary,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = youtubeKeyInput,
                        onValueChange = { youtubeKeyInput = it },
                        label = { Text("YouTube API Key") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = YtTextPrimary,
                            unfocusedTextColor = YtTextPrimary,
                            focusedBorderColor = YtRed,
                            unfocusedBorderColor = YtSurfaceVariant,
                            focusedLabelColor = YtRed,
                            unfocusedLabelColor = YtTextSecondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSaveYoutubeApiKey(youtubeKeyInput) },
                            colors = ButtonDefaults.buttonColors(containerColor = YtRed),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save API Key", color = Color.White)
                        }
                        OutlinedButton(
                            onClick = onClearThumbnailCache
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = YtTextPrimary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear Cache", color = YtTextPrimary)
                        }
                    }
                }
            }
        }
    }

    val activePickerSlot = folderPickerSlot
    if (activePickerSlot != null) {
        FolderPickerDialog(
            folders = uiState.folderPickerFolders,
            isLoading = uiState.isLoadingFolders,
            error = uiState.folderPickerError,
            onDismiss = { folderPickerSlot = null },
            onSelectFolder = { folder ->
                val current = uiState.configs[activePickerSlot] ?: AccountConfig(activePickerSlot)
                onSaveChannelConfig(
                    activePickerSlot,
                    folder.id,
                    folder.name,
                    current.youtubeChannelId
                )
                folderPickerSlot = null
            }
        )
    }
}

@Composable
private fun ChannelAccountCard(
    config: AccountConfig,
    onSignInClick: () -> Unit,
    onBrowseFoldersClick: () -> Unit,
    onSave: (folderId: String, folderName: String, ytChannelId: String) -> Unit
) {
    var folderInput by remember(config.folderId) { mutableStateOf(config.folderId) }
    var ytChannelInput by remember(config.youtubeChannelId) { mutableStateOf(config.youtubeChannelId) }

    Card(
        colors = CardDefaults.cardColors(containerColor = YtSurface),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelAvatar(slot = config.slot)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = config.slot.displayName,
                        color = YtTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (config.accountEmail.isNotBlank()) config.accountEmail else "Not signed in",
                        color = if (config.accountEmail.isNotBlank()) Color(0xFF81C784) else YtTextSecondary,
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSignInClick,
                    colors = ButtonDefaults.buttonColors(containerColor = YtSurfaceVariant),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = null,
                        tint = YtTextPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (config.accountEmail.isBlank()) "Sign In Google" else "Switch Account",
                        color = YtTextPrimary,
                        fontSize = 13.sp
                    )
                }

                OutlinedButton(
                    onClick = onBrowseFoldersClick,
                    enabled = config.accountEmail.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = if (config.accountEmail.isNotBlank()) YtTextPrimary else YtTextSecondary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pick Folder", color = YtTextPrimary, fontSize = 13.sp)
                }
            }

            if (config.folderName.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Selected Folder: ${config.folderName}",
                    color = Color(0xFF81C784),
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = folderInput,
                onValueChange = { folderInput = it },
                label = { Text("Drive Folder ID or URL") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = YtTextPrimary,
                    unfocusedTextColor = YtTextPrimary,
                    focusedBorderColor = YtRed,
                    unfocusedBorderColor = YtSurfaceVariant,
                    focusedLabelColor = YtRed,
                    unfocusedLabelColor = YtTextSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = ytChannelInput,
                onValueChange = { ytChannelInput = it },
                label = { Text("YouTube Channel URL, @handle, or ID") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = YtTextPrimary,
                    unfocusedTextColor = YtTextPrimary,
                    focusedBorderColor = YtRed,
                    unfocusedBorderColor = YtSurfaceVariant,
                    focusedLabelColor = YtRed,
                    unfocusedLabelColor = YtTextSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = { onSave(folderInput, config.folderName, ytChannelInput) },
                colors = ButtonDefaults.buttonColors(containerColor = YtRed),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save ${config.slot.displayName}", color = Color.White)
            }
        }
    }
}

@Composable
private fun FolderPickerDialog(
    folders: List<DriveFolder>,
    isLoading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSelectFolder: (DriveFolder) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtSurface,
        title = { Text("Select Google Drive Folder", color = YtTextPrimary) },
        text = {
            when {
                isLoading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = YtRed)
                        Text("Loading folders...", color = YtTextSecondary)
                    }
                }
                error != null -> {
                    Text(error, color = Color(0xFFFFB4AB), fontSize = 13.sp)
                }
                folders.isEmpty() -> {
                    Text("No folders found in this Google Drive.", color = YtTextSecondary)
                }
                else -> {
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(folders, key = { it.id }) { folder ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectFolder(folder) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = YtTextSecondary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = folder.name,
                                    color = YtTextPrimary,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = YtTextPrimary)
            }
        }
    )
}
