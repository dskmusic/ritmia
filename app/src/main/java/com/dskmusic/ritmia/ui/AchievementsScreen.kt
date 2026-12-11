package com.dskmusic.ritmia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dskmusic.ritmia.RitmiaApp

private data class Achievement(
    val es: String,
    val en: String,
    val descEs: String,
    val descEn: String,
    val unlocked: Boolean,
)

/** Logros locales: salen de las mejores marcas y de las estadísticas de Prefs (sin red ni cuentas). */
private fun buildAchievements(): List<Achievement> {
    val prefs = RitmiaApp.prefs
    val visible = RitmiaApp.store.visible()
    val bests = visible.flatMap { it.bests.values }
    val maxGrade = bests.maxOfOrNull { gradeDisplay(it.grade).toIntOrNull() ?: -1 } ?: -1
    val bestCombo = maxOf(prefs.statBestCombo, bests.maxOfOrNull { it.combo } ?: 0)
    val markedSongs = visible.count { s -> s.bests.values.any { it.score > 0 } }
    val scenesPlayed = (0..5).count { prefs.statScenesMask and (1 shl it) != 0 }

    fun a(es: String, en: String, descEs: String, descEn: String, unlocked: Boolean) =
        Achievement(es, en, descEs, descEn, unlocked)

    return listOf(
        a("Primer viaje", "First journey", "Completa tu primera partida.", "Finish your first match.", prefs.statCompleted >= 1),
        a("Calentamiento", "Warm-up", "Completa 10 partidas.", "Finish 10 matches.", prefs.statCompleted >= 10),
        a("Viaje largo", "Long journey", "Completa 50 partidas.", "Finish 50 matches.", prefs.statCompleted >= 50),
        a("Maratón zen", "Zen marathon", "Completa 150 partidas.", "Finish 150 matches.", prefs.statCompleted >= 150),
        a("Nota alta", "High grade", "Consigue una nota de 8 o más.", "Get a grade of 8 or higher.", maxGrade >= 8),
        a("Casi perfecto", "Almost perfect", "Consigue una nota de 9.", "Get a grade of 9.", maxGrade >= 9),
        a("Diez de diez", "Perfect ten", "Consigue una nota de 10.", "Get a grade of 10.", maxGrade >= 10),
        a("Combo 50", "Combo 50", "Llega a combo 50.", "Reach combo 50.", bestCombo >= 50),
        a("Combo 100", "Combo 100", "Llega a combo 100.", "Reach combo 100.", bestCombo >= 100),
        a("Combo 200", "Combo 200", "Llega a combo 200.", "Reach combo 200.", bestCombo >= 200),
        a("Puntería fina", "Fine aim", "Suma 100 perfectas.", "Total 100 perfects.", prefs.statPerfect >= 100),
        a("Ojo de halcón", "Hawk eye", "Suma 1000 perfectas.", "Total 1000 perfects.", prefs.statPerfect >= 1000),
        a("Sin pestañear", "Without blinking", "Suma 5000 perfectas.", "Total 5000 perfects.", prefs.statPerfect >= 5000),
        a("Cazadora de orbes", "Orb hunter", "Recoge 2000 orbes en total.", "Collect 2000 orbs in total.", prefs.statHits >= 2000),
        a("Intocable", "Untouchable", "Completa una partida sin fallos.", "Finish a match with no misses.", prefs.statNoMissRuns >= 1),
        a("Fortaleza", "Fortress", "Completa 10 partidas sin fallos.", "Finish 10 matches with no misses.", prefs.statNoMissRuns >= 10),
        a("Seis mundos", "Six worlds", "Juega en los 6 escenarios.", "Play in all 6 scenes.", scenesPlayed >= 6),
        a("Modo intenso", "Intense mode", "Completa una partida en Intensa.", "Finish a match on Intense.", prefs.statHardDone >= 1),
        a("Ruta corta", "Short route", "Completa una partida de duración corta.", "Finish a shortened match.", prefs.statShortDone >= 1),
        a("Canción entera", "Whole song", "Completa una canción de principio a fin.", "Finish a song from start to finish.", prefs.statFullDone >= 1),
        a("Biblioteca viajera", "Travelling library", "Deja marca en 5 canciones distintas.", "Set a best on 5 different songs.", markedSongs >= 5),
        a("Coleccionista", "Collector", "Deja marca en 15 canciones distintas.", "Set a best on 15 different songs.", markedSongs >= 15),
        a("Lluvia de puntos", "Points rain", "Suma 100.000 puntos en total.", "Total 100,000 points.", prefs.statScore >= 100_000),
        a("Millonaria", "Millionaire", "Suma 1.000.000 puntos en total.", "Total 1,000,000 points.", prefs.statScore >= 1_000_000),
    )
}

@Composable
fun AchievementsScreen(onBack: () -> Unit) {
    val achievements = remember { buildAchievements() }
    val unlockedCount = achievements.count { it.unlocked }
    val es = isEs()
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TopBar(txt("Logros", "Achievements"), onBack = onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().hintedScroll().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                txt("$unlockedCount de ${achievements.size} logros", "$unlockedCount of ${achievements.size} achievements"),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Light,
            )
            Spacer(Modifier.height(4.dp))
            achievements.forEach { ach ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(42.dp).clip(CircleShape)
                                .background(if (ach.unlocked) Color(0xFFFFC857).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (ach.unlocked) Icons.Default.EmojiEvents else Icons.Default.Lock,
                                null,
                                tint = if (ach.unlocked) Color(0xFFFFC857) else Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(
                                if (es) ach.es else ach.en,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (ach.unlocked) Color.White else Color.White.copy(alpha = 0.55f),
                            )
                            Text(
                                if (es) ach.descEs else ach.descEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = if (ach.unlocked) 0.7f else 0.4f),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
