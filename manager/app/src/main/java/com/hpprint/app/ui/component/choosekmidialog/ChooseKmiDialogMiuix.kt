package com.hpprint.app.ui.component.choosekmidialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hpprint.app.R
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.GlassDialogHost
import com.hpprint.app.ui.component.glass.glassMotionNode
import com.hpprint.app.ui.util.getCurrentKmi
import com.hpprint.app.ui.util.getSupportedKmis
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.preference.CheckboxLocation
import top.yukonga.miuix.kmp.preference.CheckboxPreference

@Composable
fun ChooseKmiDialogMiuix(
    show: Boolean,
    onDismissRequest: () -> Unit,
    onSelected: (String?) -> Unit
) {
    val supportedKMIs by produceState(initialValue = emptyList()) {
        value = getSupportedKmis()
    }
    val currentKmi by produceState(initialValue = "") {
        value = getCurrentKmi()
    }
    val currentSelection = rememberSaveable(currentKmi) { mutableStateOf(currentKmi) }
    GlassDialogHost(
        show = show,
        title = stringResource(R.string.select_kmi),
        summary = stringResource(R.string.current_kmi, currentKmi.let { it.ifBlank { "Unknown" } }),
        onDismissRequest = {
            onDismissRequest()
            currentSelection.value = currentKmi
        },
    ) {
        Column(modifier = Modifier.heightIn(max = 500.dp)) {
            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                items(supportedKMIs) { kmi ->
                    CheckboxPreference(
                        modifier = Modifier.glassMotionNode(key = "dialog_kmi_item_$kmi", horizontalOnly = true, pressEffect = false),
                        title = kmi,
                        summary = if (kmi == currentKmi) stringResource(R.string.current_device_kmi) else null,
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 14.dp),
                        checkboxLocation = CheckboxLocation.End,
                        checked = currentSelection.value == kmi,
                        holdDownState = currentSelection.value == kmi,
                        onCheckedChange = { _ ->
                            currentSelection.value = kmi
                        }
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                GlassDialogActionButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = {
                        onDismissRequest()
                        currentSelection.value = currentKmi
                    },
                    modifier = Modifier.weight(1f),
                )
                GlassDialogActionButton(
                    text = stringResource(R.string.confirm),
                    onClick = {
                        onSelected(currentSelection.value)
                        onDismissRequest()
                    },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Primary,
                    enabled = supportedKMIs.contains(currentSelection.value),
                )
            }
        }
    }
}
