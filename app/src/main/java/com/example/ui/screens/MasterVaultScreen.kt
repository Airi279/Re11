package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.VaultAccountEntry
import com.example.data.VaultCategory
import com.example.ui.components.MeltingChocolateDripHeader

/**
 * Dedicated full-screen 4-Category Cookie Vault tab for Master Mode.
 */
@Composable
fun MasterVaultScreen(
    entries: List<VaultAccountEntry>,
    isSyncConfigured: Boolean,
    hasFreeWorkerSlot: Boolean,
    isBusy: Boolean,
    modeSwitcher: @Composable () -> Unit,
    onAddBulkEntries: (String, VaultCategory) -> Unit,
    onCopyCategoryAll: (VaultCategory) -> Unit,
    onCopyIdPass: (VaultAccountEntry) -> Unit,
    onMoveCategory: (VaultAccountEntry, VaultCategory) -> Unit,
    onDeleteEntry: (VaultAccountEntry) -> Unit,
    onClearCategory: (VaultCategory) -> Unit,
    onDeployToFreeSlot: (VaultAccountEntry) -> Unit,
    onRemoteLogout: (VaultAccountEntry) -> Unit,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        MeltingChocolateDripHeader(
            title = "คลังคุกกี้",
            subtitle = "จัดการ 4 หมวด • id:pass:cookie",
            trailing = modeSwitcher
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = 112.dp
                )
            ) {
                item(key = "master_vault_full") {
                    VaultCookieCard(
                        entries = entries,
                        isSyncConfigured = isSyncConfigured,
                        hasFreeWorkerSlot = hasFreeWorkerSlot,
                        isBusy = isBusy,
                        onAddBulkEntries = onAddBulkEntries,
                        onCopyCategoryAll = onCopyCategoryAll,
                        onCopyIdPass = onCopyIdPass,
                        onMoveCategory = onMoveCategory,
                        onDeleteEntry = onDeleteEntry,
                        onClearCategory = onClearCategory,
                        onDeployToFreeSlot = onDeployToFreeSlot,
                        onRemoteLogout = onRemoteLogout,
                        onSyncNow = onSyncNow,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
