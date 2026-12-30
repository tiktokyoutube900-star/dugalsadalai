package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.FootballMatchRequest

private val COMPETITIONS = listOf(
    "Premier League",
    "Champions League",
    "La Liga",
    "Serie A",
    "AFCON",
    "World Cup",
    "CECAFA"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchAnalysisSheet(
    language: AppLanguage,
    onDismiss: () -> Unit,
    onAnalyze: (FootballMatchRequest) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var homeTeam by remember { mutableStateOf("") }
    var awayTeam by remember { mutableStateOf("") }
    var competition by remember { mutableStateOf("Premier League") }
    var notes by remember { mutableStateOf("") }

    val canSubmit = homeTeam.isNotBlank() && awayTeam.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SportsSoccer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(28.dp)
                )
                Column {
                    Text(
                        text = if (language == AppLanguage.SOMALI) "Falanqaynta Kulanka" else "Tactical Match Analyzer",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (language == AppLanguage.SOMALI) {
                            "Taatiko, meelaha muhiimka ah & saadaalin xog ku dhisan"
                        } else {
                            "Tactics, key battles & objective probability outlook"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = homeTeam,
                onValueChange = { homeTeam = it },
                label = { Text(if (language == AppLanguage.SOMALI) "Kooxda Guriga" else "Home Team") },
                placeholder = { Text("e.g., Arsenal") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("match_home_input")
            )

            OutlinedTextField(
                value = awayTeam,
                onValueChange = { awayTeam = it },
                label = { Text(if (language == AppLanguage.SOMALI) "Kooxda Martida" else "Away Team") },
                placeholder = { Text("e.g., Barcelona") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("match_away_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (language == AppLanguage.SOMALI) "Tartanka" else "Competition",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    COMPETITIONS.forEach { league ->
                        FilterChip(
                            selected = competition == league,
                            onClick = { competition = league },
                            label = { Text(league) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = {
                    Text(
                        if (language == AppLanguage.SOMALI) "Xog dheeraad ah (ikhtiyaari)" else "Injuries / form notes (optional)"
                    )
                },
                shape = RoundedCornerShape(16.dp),
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("match_notes_input")
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    onAnalyze(
                        FootballMatchRequest(
                            homeTeam = homeTeam.trim(),
                            awayTeam = awayTeam.trim(),
                            competition = competition.trim(),
                            contextNotes = notes.trim()
                        )
                    )
                    onDismiss()
                },
                enabled = canSubmit,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("launch_match_analysis_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.SportsSoccer,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (language == AppLanguage.SOMALI) "Bilow Falanqaynta" else "Analyze This Match",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
