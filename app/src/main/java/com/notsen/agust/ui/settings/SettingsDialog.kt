package com.notsen.agust.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notsen.agust.BuildConfig
import com.notsen.agust.NotsenApplication
import com.notsen.agust.data.model.PageTemplate
import com.notsen.agust.data.repository.SyncState
import androidx.compose.material.icons.filled.Palette
import com.notsen.agust.ui.theme.NotsenThemeId
import com.notsen.agust.ui.theme.BrandBlue
import com.notsen.agust.ui.theme.BrandBlueLight
import com.notsen.agust.ui.theme.EmeraldGreen
import com.notsen.agust.ui.theme.Slate100
import com.notsen.agust.ui.theme.Slate200
import com.notsen.agust.ui.theme.Slate400
import com.notsen.agust.ui.theme.Slate700
import com.notsen.agust.ui.theme.Slate900
import kotlinx.coroutines.launch

@Composable
fun SettingsDialog(
    onDismiss: () -> Unit
) {
    val app = NotsenApplication.instance
    val syncManager = app.supabaseSyncManager
    val repo = app.notesRepository
    val scope = rememberCoroutineScope()

    val syncState by syncManager.syncState.collectAsState()
    val folders by repo.folders.collectAsState()
    val docs by repo.documents.collectAsState()
        val isAutoSyncEnabled by repo.isAutoSyncEnabled.collectAsState()
    val currentThemeId by repo.themeId.collectAsState()

    var defaultTemplate by remember { mutableStateOf(PageTemplate.GRID) }
    var preferStylusOnly by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "⚙️ Ayarlar",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Section: Tema & G�r�n�m (Notsen Design System)
                Text(
                    text = "NOTSEN TEMA & G�R�N�M",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = Slate400,
                        letterSpacing = 1.sp
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Marka Temas� ()",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NotsenThemeId.values().take(4).forEach { themeOption ->
                            val isSelected = currentThemeId == themeOption
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(themeOption.bgPrimary)
                                    .clickable { repo.setThemeId(themeOption) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(themeOption.accentPrimary)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = themeOption.name.take(4),
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) themeOption.accentPrimary else themeOption.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = Slate200)
                Spacer(modifier = Modifier.height(16.dp))
                // Section: Çizim & Kalem
                Text(
                    text = "ÇİZİM VE DEFTER",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = Slate400,
                        letterSpacing = 1.sp
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { preferStylusOnly = !preferStylusOnly }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (preferStylusOnly) Icons.Default.PanTool else Icons.Default.Gesture,
                        contentDescription = null,
                        tint = BrandBlue,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Avuç İçi Engelleme (Stylus)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Derste sadece kalem çizer, parmak kaydırır/zoom yapar",
                            fontSize = 12.sp,
                            color = Slate400
                        )
                    }
                    Switch(
                        checked = preferStylusOnly,
                        onCheckedChange = { preferStylusOnly = it }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = Slate200)
                Spacer(modifier = Modifier.height(16.dp))

                // Section: Bulut & Supabase
                Text(
                    text = "BULUT SENKRONİZASYONU (SUPABASE)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = Slate400,
                        letterSpacing = 1.sp
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))

                // Auto-sync Toggle Switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { repo.setAutoSyncEnabled(!isAutoSyncEnabled) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudSync,
                        contentDescription = null,
                        tint = BrandBlue,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Otomatik Bulut Yedekleme", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Notu kapattığında çizimleri ve başlıkları sessizce Supabase'e yedekler",
                            fontSize = 12.sp,
                            color = Slate400
                        )
                    }
                    Switch(
                        checked = isAutoSyncEnabled,
                        onCheckedChange = { repo.setAutoSyncEnabled(it) }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Slate100)
                        .padding(12.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Cloud, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Notsen Supabase Projesi",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "URL: ${if (BuildConfig.SUPABASE_URL.isNotEmpty()) BuildConfig.SUPABASE_URL else "Tanımlı değil"}",
                            fontSize = 11.sp,
                            color = Slate700
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when (syncState) {
                                is SyncState.Syncing -> "⏳ Senkronize ediliyor (Çizimler dahil)..."
                                is SyncState.Success -> "✅ ${(syncState as SyncState.Success).message}"
                                is SyncState.Error -> "⚠️ ${(syncState as SyncState.Error).error}"
                                SyncState.Idle -> "💤 Beklemede (${if (isAutoSyncEnabled) "Otomatik yedekleme açık" else "Manuel mod"})"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = when (syncState) {
                                is SyncState.Success -> EmeraldGreen
                                is SyncState.Error -> Color.Red
                                else -> Slate700
                            }
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    syncManager.syncAll(folders, docs, app.storageManager, repo)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                            modifier = Modifier.fillMaxWidth().height(36.dp)
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Şimdi Buluta Yedekle (Çizimler Dahil)", fontSize = 12.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = Slate200)
                Spacer(modifier = Modifier.height(16.dp))

                // Section: Depolama & İstatistik
                Text(
                    text = "DEPOLAMA BİLGİSİ",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = Slate400,
                        letterSpacing = 1.sp
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Toplam Klasör:", fontSize = 13.sp, color = Slate700)
                    Text("${folders.size} adet", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Toplam Belge / PDF / Defter:", fontSize = 13.sp, color = Slate700)
                    Text("${docs.size} adet", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = Slate200)
                Spacer(modifier = Modifier.height(16.dp))

                // Section: Hakkında
                Text(
                    text = "HAKKINDA",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = Slate400,
                        letterSpacing = 1.sp
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("Notsen Not (Tablet & Telefon)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Sürüm 1.0.0 • Offline-First + Supabase Cloud", fontSize = 12.sp, color = Slate400)
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Slate900)
            ) {
                Text("Kapat")
            }
        }
    )
}
