package com.duorank.gankflashtimer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duorank.gankflashtimer.data.AppSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: AppSettings,
    isTestingGemini: Boolean,
    geminiTestStatus: String?,
    isTestingRiot: Boolean,
    riotTestStatus: String?,
    onTestGemini: (String) -> Unit,
    onTestRiot: (String, String) -> Unit,
    onTestAlertSound: () -> Unit,
    onSave: (geminiKey: String, geminiModel: String, riotKey: String, riotId: String, platform: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var geminiKey by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var geminiModel by remember(settings.geminiModel) { mutableStateOf(settings.geminiModel) }
    var riotKey by remember(settings.riotApiKey) { mutableStateOf(settings.riotApiKey) }
    var myRiotId by remember(settings.myRiotId) { mutableStateOf(settings.myRiotId) }
    var showGeminiKey by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = HextechColors.HextechGold,
        unfocusedBorderColor = HextechColors.BorderSubtle,
        focusedTextColor = HextechColors.TextPrimary,
        unfocusedTextColor = HextechColors.TextPrimary,
        focusedLabelColor = HextechColors.HextechGold,
        unfocusedLabelColor = HextechColors.TextSecondary
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HextechColors.SurfaceDark,
        contentColor = HextechColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "API · 소환사 연동 설정",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = HextechColors.HextechGold
            )

            // Gemini API Key (Google AI Pro Developer Credit)
            OutlinedTextField(
                value = geminiKey,
                onValueChange = { geminiKey = it },
                label = { Text("Gemini API 키 (로딩화면 촬영 인식)") },
                placeholder = { Text("AIza...", color = HextechColors.TextMuted) },
                visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Text(
                        text = if (showGeminiKey) "숨김" else "보기",
                        color = HextechColors.CosmicCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable { showGeminiKey = !showGeminiKey }
                            .padding(horizontal = 8.dp)
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = geminiModel,
                    onValueChange = { geminiModel = it },
                    label = { Text("모델 (비우면 자동)") },
                    placeholder = { Text("gemini-3.8-flash", color = HextechColors.TextMuted, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors
                )
                OutlinedButton(
                    onClick = { onTestGemini(geminiKey) },
                    enabled = !isTestingGemini && geminiKey.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(54.dp)
                ) {
                    Text(
                        text = if (isTestingGemini) "확인 중..." else "키 확인",
                        color = HextechColors.CosmicCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (geminiTestStatus != null) {
                Text(
                    text = geminiTestStatus,
                    fontSize = 12.sp,
                    color = if ("성공" in geminiTestStatus) HextechColors.SafeEmerald else HextechColors.DangerCrimson
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HextechColors.BorderSubtle)
            )

            // My Riot ID
            OutlinedTextField(
                value = myRiotId,
                onValueChange = { myRiotId = it },
                label = { Text("내 소환사명#태그 (실시간 우통·진영 자동 인식)") },
                placeholder = { Text("예: 내닉네임#KR1", color = HextechColors.TextMuted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors
            )

            // Riot API Key
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = riotKey,
                    onValueChange = { riotKey = it },
                    label = { Text("Riot API 키 (우통 8347 자동 확인)") },
                    placeholder = { Text("RGAPI-...", color = HextechColors.TextMuted) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors
                )
                OutlinedButton(
                    onClick = { onTestRiot(riotKey, settings.riotPlatform) },
                    enabled = !isTestingRiot && riotKey.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(54.dp)
                ) {
                    Text(
                        text = if (isTestingRiot) "확인 중..." else "Riot 확인",
                        color = HextechColors.HextechGold,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (riotTestStatus != null) {
                Text(
                    text = riotTestStatus,
                    fontSize = 12.sp,
                    color = if ("성공" in riotTestStatus) HextechColors.SafeEmerald else HextechColors.DangerCrimson
                )
            }

            Text(
                text = "개발자 키(RGAPI)는 24시간마다 갱신되며, 만료 시 로딩화면 '영감' 룬 자동 판별 및 OP.GG 실시간 탭으로 즉시 전환됩니다.",
                fontSize = 11.sp,
                color = HextechColors.TextSecondary,
                lineHeight = 16.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = onTestAlertSound,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "🔊 알림 소리 · 진동 테스트",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = HextechColors.CosmicCyan
                )
            }

            Button(
                onClick = {
                    onSave(geminiKey, geminiModel, riotKey, myRiotId, settings.riotPlatform)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HextechColors.HextechGold,
                    contentColor = Color(0xFF0A0E14)
                )
            ) {
                Text("저장", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
