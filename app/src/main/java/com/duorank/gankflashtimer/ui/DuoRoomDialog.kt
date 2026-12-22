package com.duorank.gankflashtimer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duorank.gankflashtimer.R
import com.duorank.gankflashtimer.domain.DuoConnectionState
import com.duorank.gankflashtimer.domain.DuoMemberRole
import com.duorank.gankflashtimer.domain.DuoSyncPolicy
import com.duorank.gankflashtimer.domain.DuoUiState

@Composable
fun DuoRoomDialog(
    duoState: DuoUiState,
    lastRoomCode: String,
    onCreateRoom: () -> Unit,
    onJoinRoom: (String) -> Unit,
    onLeaveRoom: () -> Unit,
    onClearError: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var codeInput by remember { mutableStateOf("") }
    val isConnecting = duoState.connectionState == DuoConnectionState.CONNECTING

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HextechColors.SurfaceDark,
        shape = AppShapes.Card,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_hex_duo),
                    contentDescription = null,
                    tint = if (duoState.isConnected) HextechColors.SafeEmerald else HextechColors.PrimaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "듀오 실시간 동기화",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = HextechColors.TextPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (duoState.isConnected) {
                    val presenceColor = when {
                        duoState.connectionState == DuoConnectionState.RECONNECTING -> HextechColors.WarningAmber
                        duoState.isPartnerOnline -> HextechColors.SafeEmerald
                        else -> HextechColors.WarningAmber
                    }
                    val presenceBg = when {
                        duoState.connectionState == DuoConnectionState.RECONNECTING -> HextechColors.WarningBg
                        duoState.isPartnerOnline -> HextechColors.SafeBg
                        else -> HextechColors.WarningBg
                    }
                    val presenceText = when {
                        duoState.connectionState == DuoConnectionState.RECONNECTING -> "재연결 중..."
                        duoState.isPartnerOnline -> "듀오 연결됨 (${duoState.onlineMemberCount.coerceAtLeast(2)}/2)"
                        else -> "듀오 대기 중 (${duoState.onlineMemberCount.coerceAtLeast(1)}/2)"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AppShapes.Control)
                            .background(presenceBg)
                            .border(1.dp, presenceColor.copy(alpha = 0.6f), AppShapes.Control)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(presenceColor)
                            )
                            Text(
                                text = presenceText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = presenceColor
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(AppShapes.Chip)
                                .background(HextechColors.SurfaceElevated)
                                .border(1.dp, HextechColors.BorderSubtle, AppShapes.Chip)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = duoState.myRole.labelKo,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (duoState.myRole == DuoMemberRole.HOST) {
                                    HextechColors.FlashGold
                                } else {
                                    HextechColors.CosmicCyan
                                }
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AppShapes.Card)
                            .background(HextechColors.SurfaceCard)
                            .border(1.dp, HextechColors.BorderStrong, AppShapes.Card)
                            .padding(vertical = 12.dp, horizontal = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "방 코드 (듀오에게 공유)",
                            fontSize = 11.sp,
                            color = HextechColors.TextSecondary
                        )
                        Text(
                            text = duoState.roomCode,
                            style = TextStyle(
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.TextPrimary,
                                letterSpacing = 4.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            textAlign = TextAlign.Center
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(AppShapes.Control)
                                    .background(HextechColors.SurfaceElevated)
                                    .border(1.dp, HextechColors.BorderSubtle, AppShapes.Control)
                                    .clickable {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Duo Room Code", duoState.roomCode))
                                        Toast.makeText(context, "방 코드 복사됨: ${duoState.roomCode}", Toast.LENGTH_SHORT).show()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "코드 복사",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HextechColors.TextPrimary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(AppShapes.Control)
                                    .background(HextechColors.CyanSurface)
                                    .border(1.dp, HextechColors.CosmicCyan.copy(alpha = 0.6f), AppShapes.Control)
                                    .clickable {
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "갱·스펠 타이머 듀오 방 코드: ${duoState.roomCode}"
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "방 코드 공유"))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "공유",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HextechColors.CosmicCyan
                                )
                            }
                        }
                    }

                    Text(
                        text = "스펠·궁극기·정글 동선·오브젝트·게임 시계가 실시간 공유됩니다. 방장이 Riot 자동 감지를 켜두면 참여자는 키 없이도 함께 연동됩니다.",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = HextechColors.TextSecondary
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clip(AppShapes.Control)
                            .background(HextechColors.DangerBg)
                            .border(1.dp, HextechColors.DangerBorder, AppShapes.Control)
                            .clickable { onLeaveRoom() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "방 나가기",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.DangerCrimson
                        )
                    }
                } else {
                    Text(
                        text = "6자리 방 코드로 각자 집에서도 점멸·궁극기·오브젝트·시계를 실시간으로 맞춥니다.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = HextechColors.TextSecondary
                    )

                    Button(
                        onClick = {
                            onClearError()
                            onCreateRoom()
                        },
                        enabled = !isConnecting,
                        shape = AppShapes.Control,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HextechColors.PrimaryAccent,
                            contentColor = HextechColors.OnAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = HextechColors.OnAccent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("연결 중...", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        } else {
                            Text("새 듀오 방 만들기", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { raw ->
                                codeInput = DuoSyncPolicy.normalizeRoomCode(raw)
                                if (duoState.errorMessage != null) onClearError()
                            },
                            singleLine = true,
                            enabled = !isConnecting,
                            placeholder = {
                                Text(
                                    text = "6자리 코드 입력",
                                    fontSize = 12.sp,
                                    color = HextechColors.TextMuted
                                )
                            },
                            textStyle = TextStyle(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.TextPrimary,
                                letterSpacing = 2.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            shape = AppShapes.Control,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HextechColors.CosmicCyan,
                                unfocusedBorderColor = HextechColors.BorderStrong,
                                focusedContainerColor = HextechColors.SurfaceCard,
                                unfocusedContainerColor = HextechColors.SurfaceCard,
                                cursorColor = HextechColors.CosmicCyan
                            ),
                            modifier = Modifier.weight(1f)
                        )

                        val canJoin = !isConnecting && DuoSyncPolicy.isValidRoomCode(codeInput)
                        Box(
                            modifier = Modifier
                                .height(50.dp)
                                .clip(AppShapes.Control)
                                .background(
                                    if (canJoin) HextechColors.CyanSurface else HextechColors.SurfaceElevated
                                )
                                .border(
                                    1.dp,
                                    if (canJoin) HextechColors.CosmicCyan else HextechColors.BorderSubtle,
                                    AppShapes.Control
                                )
                                .clickable(enabled = canJoin) { onJoinRoom(codeInput) }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "참여",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (canJoin) HextechColors.CosmicCyan else HextechColors.TextMuted
                            )
                        }
                    }

                    val normalizedLast = DuoSyncPolicy.normalizeRoomCode(lastRoomCode)
                    if (DuoSyncPolicy.isValidRoomCode(normalizedLast)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .clip(AppShapes.Control)
                                .background(HextechColors.SurfaceCard)
                                .border(1.dp, HextechColors.BorderSubtle, AppShapes.Control)
                                .clickable(enabled = !isConnecting) { onJoinRoom(normalizedLast) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "최근 방 재접속: $normalizedLast",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.TextPrimary
                            )
                        }
                    }

                    duoState.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(AppShapes.Control)
                                .background(HextechColors.DangerBg)
                                .border(1.dp, HextechColors.DangerBorder, AppShapes.Control)
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = err,
                                fontSize = 11.5.sp,
                                color = HextechColors.DangerTextSoft
                            )
                        }
                    }

                    Text(
                        text = "API 키·음성 설정은 동기화되지 않고 내 폰에만 보관됩니다.",
                        fontSize = 10.5.sp,
                        color = HextechColors.TextMuted
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기", color = HextechColors.TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}
