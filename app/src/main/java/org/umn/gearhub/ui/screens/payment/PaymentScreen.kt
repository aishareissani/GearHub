package org.umn.gearhub.ui.screens.payment

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import org.umn.gearhub.data.repository.PaymentMethodRepository
import org.umn.gearhub.data.model.PaymentMethod
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.ui.components.GearHubHeader
import org.umn.gearhub.ui.components.PrimaryButton
import org.umn.gearhub.ui.theme.GearHubTheme
import org.umn.gearhub.util.DateUtils
import org.umn.gearhub.util.PriceCalculator
import org.umn.gearhub.util.formatRupiah

@Composable
fun PaymentScreen(
    viewModel: PaymentViewModel,
    onBack: () -> Unit,
    onPaid: (gearId: Int, pickup: Long, returnDate: Long, methodId: Int) -> Unit,
    modifier: Modifier = Modifier,
    syncState: SyncIndicatorState? = null
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(state.isPaid) {
        val gear = state.gear
        if (state.isPaid && gear != null) {
            onPaid(gear.id, state.pickupMillis, state.returnMillis, state.selectedMethodId)
        }
    }

    PaymentContent(
        state = state,
        onBack = onBack,
        onMethodSelected = viewModel::onMethodSelected,
        onPay = viewModel::onPay,
        syncState = syncState,
        modifier = modifier
    )
}

@Composable
fun PaymentContent(
    state: PaymentUiState,
    onBack: () -> Unit,
    onMethodSelected: (Int) -> Unit,
    onPay: () -> Unit,
    modifier: Modifier = Modifier,
    syncState: SyncIndicatorState? = null
) {
    if (state.gear == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Data pembayaran tidak ditemukan", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onBack) { Text("Kembali") }
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
    ) {
        GearHubHeader(title = "Pembayaran", onBack = onBack, syncState = syncState)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Metode", style = MaterialTheme.typography.titleLarge)
            PaymentMethodRepository.list.forEach { method ->
                val desc = if (method.isBalance) formatRupiah(state.userBalance) else method.description
                MethodCard(
                    method = method.copy(description = desc),
                    selected = state.selectedMethodId == method.id,
                    enabled = state.isMethodEnabled(method.id),
                    disabledReason = if (method.isBalance) "Saldo tidak cukup" else "Saldo kurang untuk deposit",
                    onClick = { onMethodSelected(method.id) }
                )
            }
            Text(
                "Deposit ${formatRupiah(PriceCalculator.DEPOSIT)} selalu ditahan dari Saldo GearHub dan " +
                    "dikembalikan setelah pemilik mengonfirmasi pengembalian gear.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.surfaceVariant,
                thickness = 2.dp
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Total",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                Text(formatRupiah(state.totalPrice), style = MaterialTheme.typography.titleLarge)
            }
            val saldoCharge = state.saldoChargeFor(state.selectedMethodId)
            if (saldoCharge < state.totalPrice) {
                val methodName = PaymentMethodRepository.getById(state.selectedMethodId)?.name.orEmpty()
                Text(
                    "${formatRupiah(state.totalPrice - saldoCharge)} via $methodName · " +
                        "deposit ${formatRupiah(saldoCharge)} dari Saldo GearHub",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            state.errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            PrimaryButton(
                text = "Bayar",
                onClick = onPay,
                isLoading = state.isLoading,
                loadingText = "Memproses pembayaran..."
            )
        }
    }
}

@Composable
private fun MethodCard(
    method: PaymentMethod,
    selected: Boolean,
    enabled: Boolean,
    disabledReason: String,
    onClick: () -> Unit
) {
    val container = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    else MaterialTheme.colorScheme.surfaceVariant
    val borderColor = if (selected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.surfaceVariant

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = container,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(method.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (enabled) method.description else "${method.description} - $disabledReason",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RadioButton(
                selected = selected,
                onClick = null,
                enabled = enabled,
                colors = RadioButtonDefaults.colors(
                    selectedColor = MaterialTheme.colorScheme.primary,
                    unselectedColor = MaterialTheme.colorScheme.outline
                )
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun PaymentContentPreview() {
    val today = DateUtils.todayUtcMillis()
    GearHubTheme {
        PaymentContent(
            state = PaymentUiState(
                gear = null,
                pickupMillis = today + DateUtils.DAY_MILLIS,
                returnMillis = today + 4 * DateUtils.DAY_MILLIS,
                userBalance = 250000
            ),
            onBack = {},
            onMethodSelected = {},
            onPay = {}
        )
    }
}
