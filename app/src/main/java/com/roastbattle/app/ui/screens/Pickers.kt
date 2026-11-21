package com.roastbattle.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.roastbattle.app.i18n.BattleLanguage

/** Horizontal chips to choose the battle language. */
@Composable
fun BattleLanguagePicker(selected: BattleLanguage, onPick: (BattleLanguage) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
        items(BattleLanguage.entries) { lang ->
            FilterChip(selected = lang == selected, onClick = { onPick(lang) }, label = { Text(lang.autonym) })
        }
    }
}
