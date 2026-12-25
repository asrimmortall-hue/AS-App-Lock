package com.asapplock.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asapplock.core.theme.DeepPurple
import com.asapplock.core.theme.ElectricBlueBright
import com.asapplock.core.theme.SoftPurple
import com.asapplock.data.model.AppInfo
import com.asapplock.ui.components.AppIconImage
import com.asapplock.ui.components.AsAppLockTopBar
import com.asapplock.ui.components.StatusPill

private enum class AppFilter(val label: String) {
    ALL("All"),
    LOCKED("Locked"),
    UNLOCKED("Unlocked")
}

@Composable
fun AllAppsScreen(
    apps: List<AppInfo>,
    isLoading: Boolean,
    onBack: () -> Unit,
    onToggleAppLock: (AppInfo, Boolean) -> Unit,
    onBatchLock: (List<AppInfo>) -> Unit,
    onBatchUnlock: (List<AppInfo>) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(AppFilter.ALL) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedPackages by remember { mutableStateOf(setOf<String>()) }

    val filteredApps = remember(apps, searchQuery, activeFilter) {
        apps.filter { app ->
            val matchesQuery = searchQuery.isBlank() ||
                app.label.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (activeFilter) {
                AppFilter.ALL -> true
                AppFilter.LOCKED -> app.isLocked
                AppFilter.UNLOCKED -> !app.isLocked
            }
            matchesQuery && matchesFilter
        }
    }

    val lockedCount = remember(apps) { apps.count { it.isLocked } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        AsAppLockTopBar(
            title = if (multiSelectMode) "${selectedPackages.size} Selected" else "All Apps",
            subtitle = "$lockedCount of ${apps.size} protected",
            onBack = {
                if (multiSelectMode) {
                    multiSelectMode = false
                    selectedPackages = emptySet()
                } else {
                    onBack()
                }
            },
            actions = {
                IconButton(
                    onClick = {
                        multiSelectMode = !multiSelectMode
                        if (!multiSelectMode) selectedPackages = emptySet()
                    }
                ) {
                    Icon(
                        imageVector = if (multiSelectMode) Icons.Rounded.Close else Icons.Rounded.Checklist,
                        contentDescription = "Multi-select apps",
                        tint = if (multiSelectMode) SoftPurple else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        )

        // Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search installed apps…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricBlueBright,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Filter Chips + Select All shortcut
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppFilter.entries.forEach { filter ->
                val count = when (filter) {
                    AppFilter.ALL -> apps.size
                    AppFilter.LOCKED -> lockedCount
                    AppFilter.UNLOCKED -> apps.size - lockedCount
                }
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = { activeFilter = filter },
                    label = { Text("${filter.label} ($count)") }
                )
            }
        }

        // Batch Actions Bar
        AnimatedVisibility(visible = multiSelectMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedPackages.size == filteredApps.size && filteredApps.isNotEmpty()) {
                        "Clear"
                    } else {
                        "Select all"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricBlueBright,
                    modifier = Modifier.clickable {
                        selectedPackages = if (selectedPackages.size == filteredApps.size) {
                            emptySet()
                        } else {
                            filteredApps.map { it.packageName }.toSet()
                        }
                    }
                )
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        val targets = apps.filter { it.packageName in selectedPackages }
                        onBatchLock(targets)
                        multiSelectMode = false
                        selectedPackages = emptySet()
                    },
                    enabled = selectedPackages.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepPurple),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Lock")
                }
                Button(
                    onClick = {
                        val targets = apps.filter { it.packageName in selectedPackages }
                        onBatchUnlock(targets)
                        multiSelectMode = false
                        selectedPackages = emptySet()
                    },
                    enabled = selectedPackages.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(
                        Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Unlock", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = SoftPurple)
            }
        } else if (filteredApps.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No matching apps found",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    val isSelected = app.packageName in selectedPackages
                    val cardBorder = when {
                        isSelected -> ElectricBlueBright
                        app.isLocked -> DeepPurple.copy(alpha = 0.7f)
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    }
                    val cardBg = when {
                        isSelected -> ElectricBlueBright.copy(alpha = 0.12f)
                        app.isLocked -> DeepPurple.copy(alpha = 0.12f)
                        else -> MaterialTheme.colorScheme.surface
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                            .clickable {
                                if (multiSelectMode) {
                                    selectedPackages = if (isSelected) {
                                        selectedPackages - app.packageName
                                    } else {
                                        selectedPackages + app.packageName
                                    }
                                } else {
                                    onToggleAppLock(app, !app.isLocked)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (multiSelectMode) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { checked ->
                                    selectedPackages = if (checked) {
                                        selectedPackages + app.packageName
                                    } else {
                                        selectedPackages - app.packageName
                                    }
                                }
                            )
                        }

                        AppIconImage(
                            drawable = app.icon,
                            contentDescription = app.label,
                            size = 44.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (app.isLocked) {
                                    StatusPill(text = "Locked", color = SoftPurple)
                                }
                            }
                            Text(
                                text = app.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))

                        if (multiSelectMode && isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = ElectricBlueBright
                            )
                        } else if (!multiSelectMode) {
                            Switch(
                                checked = app.isLocked,
                                onCheckedChange = { onToggleAppLock(app, it) },
                                thumbContent = {
                                    Icon(
                                        imageVector = if (app.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = DeepPurple,
                                    checkedThumbColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
