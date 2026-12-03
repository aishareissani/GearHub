package org.umn.gearhub.ui.screens.mygears

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.ui.components.EmptyStateView
import org.umn.gearhub.ui.components.GearCard
import org.umn.gearhub.ui.components.GearHubHeader
import org.umn.gearhub.ui.components.PrimaryButton

@Composable
fun MyGearsScreen(
    currentUserId: String?,
    ownerName: String,
    onBack: () -> Unit,
    onGearClick: (Int) -> Unit,
    onAddGearClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val myGears = GearRepository.list.filter {
        it.ownerId == currentUserId || it.ownerName.equals(ownerName, ignoreCase = true)
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            Column(modifier = Modifier.statusBarsPadding()) {
                GearHubHeader(title = "Gear Saya", onBack = onBack)
            }
        }
    ) { innerPadding ->
        if (myGears.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    EmptyStateView(
                        title = "Belum ada gear yang kamu sewakan",
                        subtitle = "Tambahkan gear kamu agar bisa disewa oleh pengguna lain.",
                        icon = Icons.Outlined.Inventory2
                    )
                    PrimaryButton(
                        text = "Tambah gear sekarang",
                        onClick = onAddGearClick
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(myGears, key = { it.id }) { gear ->
                    GearCard(
                        gear = gear,
                        onClick = { onGearClick(gear.id) }
                    )
                }
            }
        }
    }
}
