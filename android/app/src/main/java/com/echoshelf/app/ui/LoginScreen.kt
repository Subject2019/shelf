package com.echoshelf.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echoshelf.app.AppGraph
import com.echoshelf.app.ui.components.BrandButton
import com.echoshelf.app.ui.components.GlassCard
import com.echoshelf.app.ui.theme.ShelfTheme
import com.echoshelf.app.ui.theme.ShelfTextFieldColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LoginScreen(graph: AppGraph, onLoggedIn: () -> Unit) {
    val c = ShelfTheme.colors
    var server by remember { mutableStateOf(graph.auth.serverUrl) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val serverFocus = remember { FocusRequester() }
    val usernameFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }

    fun submit() {
        if (loading) return
        error = null
        if (server.isBlank() || username.isBlank() || password.isBlank()) {
            error = "服务器地址、用户名、密码都要填"
            return
        }
        loading = true
        scope.launch {
            runCatching { graph.login(server.trim(), username.trim(), password) }
                .onSuccess { onLoggedIn() }
                .onFailure { error = it.message ?: "网络异常，请确认后端服务已启动" }
            loading = false
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "shelf",
                    style = TextStyle(
                        brush = c.brandGradient,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("shelf", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Text("自托管有声书", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                }
            }

            Spacer(Modifier.height(20.dp))

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column {
                        Text("登录", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                        Text(
                            "使用你的账号继续收听，登录状态会保持 30 天。",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    FieldLabel("服务器地址")
                    LoginTextField(
                        value = server,
                        onValueChange = { server = it; error = null },
                        placeholder = "http://192.168.1.10:8080",
                        focusRequester = serverFocus,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { runCatching { usernameFocus.requestFocus() } },
                        ),
                    )

                    FieldLabel("用户名")
                    LoginTextField(
                        value = username,
                        onValueChange = { username = it; error = null },
                        placeholder = "admin",
                        focusRequester = usernameFocus,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(
                            onNext = { runCatching { passwordFocus.requestFocus() } },
                        ),
                    )

                    FieldLabel("密码")
                    LoginTextField(
                        value = password,
                        onValueChange = { password = it; error = null },
                        placeholder = "请输入密码",
                        focusRequester = passwordFocus,
                        visualTransformation = if (reveal) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                keyboard?.hide()
                                submit()
                            },
                        ),
                        trailingIcon = {
                            TextButton(onClick = { reveal = !reveal }) {
                                Text(
                                    if (reveal) "隐藏" else "显示",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary,
                                )
                            }
                        },
                    )

                    if (error != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.error.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                                .border(1.dp, c.error.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Text(
                                error!!,
                                color = c.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    BrandButton(
                        text = if (loading) "请稍候…" else "登录",
                        onClick = ::submit,
                        enabled = !loading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Text(
                "填 NAS 或服务器的局域网地址，例如 http://192.168.1.10:8080",
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun LoginTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    focusRequester: FocusRequester,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val c = ShelfTheme.colors
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }

    // 部分系统/输入法（含无 GMS 的设备）在输入框触摸聚焦后不会自动弹出 IME，
    // 这里在聚焦后显式唤起软键盘。
    LaunchedEffect(focused) {
        if (focused) {
            delay(80)
            keyboard?.show()
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = c.textTertiary) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = ShelfTextFieldColors(),
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        trailingIcon = trailingIcon,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused },
    )
}

@Composable
private fun FieldLabel(text: String) {
    val c = ShelfTheme.colors
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = c.textSecondary,
        modifier = Modifier.padding(bottom = 2.dp),
    )
}
