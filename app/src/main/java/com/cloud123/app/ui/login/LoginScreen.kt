package com.cloud123.app.ui.login

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cloud123.app.AppGraph
import com.cloud123.app.R
import com.cloud123.app.ui.components.PublicDisclosureDialog
import com.cloud123.app.ui.components.PublicDisclosureDocument
import com.cloud123.app.ui.components.SafetyVerifyConfig
import com.cloud123.app.ui.components.SafetyVerifySheet
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.MiuixSymbols
import com.cloud123.app.ui.theme.Radius
import com.cloud123.app.ui.theme.Space
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 登录页：品牌区 + 填充式表单，布局与鸿蒙端 auth/LoginView 对齐。 */
@Composable
fun LoginScreen() {
    val vm: LoginViewModel = viewModel(
        factory = viewModelFactory { initializer { LoginViewModel(AppGraph.auth) } },
    )
    var passport by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    val passwordFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val enabled = passport.isNotBlank() && password.isNotEmpty() && !vm.busy
    val submit: () -> Unit = {
        if (passport.isNotBlank() && password.isNotEmpty() && !vm.busy) {
            keyboard?.hide()
            vm.submit(passport, password)
        }
    }

    LoginContent(
        passport = passport,
        password = password,
        enabled = enabled,
        busy = vm.busy,
        errorText = vm.errorText,
        passwordFocus = passwordFocus,
        onPassportChange = { passport = it; vm.clearError() },
        onPasswordChange = { password = it; vm.clearError() },
        submit = submit,
        onOpenPrivacy = { showPrivacy = true },
    )

    if (showPrivacy) {
        PublicDisclosureDialog(PublicDisclosureDocument.PRIVACY) { showPrivacy = false }
    }

    vm.verifyPassport?.let { verifyPassport ->
        SafetyVerifySheet(
            SafetyVerifyConfig(
                passport = verifyPassport,
                sendSms = { captcha -> AppGraph.auth.sendLoginSmsCode(verifyPassport, captcha) },
                checkSms = { code -> AppGraph.auth.checkLoginSmsCode(verifyPassport, code) },
                onConfirm = { code -> vm.confirmVerify(code) },
                onSuccess = {},
                onDismiss = { vm.dismissVerify() },
            ),
        )
    }
}

@Composable
private fun LoginField(
    icon: ImageVector,
    value: String,
    placeholder: String,
    imeAction: ImeAction,
    onValueChange: (String) -> Unit,
    onImeAction: () -> Unit,
    keyboardType: KeyboardType,
    focusRequester: FocusRequester? = null,
) {
    var revealed by remember { mutableStateOf(false) }
    val isPassword = keyboardType == KeyboardType.Password
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = placeholder,
        useLabelAsPlaceholder = true,
        modifier = Modifier.fillMaxWidth().then(
            if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
        ),
        colors = TextFieldDefaults.textFieldColors(labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary),
        leadingIcon = {
            Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                Icon(icon, null, modifier = Modifier.size(Control.iconMd), tint = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        },
        trailingIcon = if (isPassword) {
            {
                IconButton(onClick = { revealed = !revealed }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = if (revealed) MiuixSymbols.hide else MiuixSymbols.show,
                        modifier = Modifier.size(Control.iconMd),
                        tint = if (revealed) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        contentDescription = if (revealed) "隐藏密码" else "显示密码",
                    )
                }
            }
        } else null,
        singleLine = true,
        visualTransformation = if (isPassword && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = imeAction,
        ),
        keyboardActions = KeyboardActions(onNext = { onImeAction() }, onDone = { onImeAction() }),
    )
}

@Composable
internal fun LoginContent(
    passport: String,
    password: String,
    enabled: Boolean,
    busy: Boolean,
    errorText: String,
    passwordFocus: FocusRequester = remember { FocusRequester() },
    onPassportChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    submit: () -> Unit,
    onOpenPrivacy: () -> Unit = {},
) {
    val colors = MiuixTheme.colorScheme
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val accountFocus = remember { FocusRequester() }
    var emailMode by rememberSaveable { mutableStateOf('@' in passport) }
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(lerp(colors.surface, colors.primary, 0.09f), colors.surface, colors.surface)),
            )
            .safeDrawingPadding().imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxHeight < 600.dp
        val narrow = maxWidth <= 360.dp
        val inset = if (narrow || compact) Space.sm else Space.md
        Column(
            modifier = Modifier.widthIn(max = 448.dp).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = if (narrow) Space.md else Space.xl, vertical = Space.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(if (compact) 56.dp else Control.avatarSize)) {
                Image(
                    painter = painterResource(R.drawable.ic_brand),
                    contentDescription = "123云盘",
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(if (compact) Radius.md else Radius.lg)),
                )
            }
            Spacer(Modifier.height(if (compact) Space.xs else Space.md))
            Text(
                text = "123云盘",
                fontSize = FontSize.metric,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
            )
            Spacer(Modifier.height(Space.xxs))
            Text(
                text = "第三方独立客户端 · 与官方无关联",
                fontSize = FontSize.caption,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
                color = colors.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(if (compact) Space.md else Space.xxl))
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(inset)) {
                Column(verticalArrangement = Arrangement.spacedBy(if (compact) Space.sm else Space.md)) {
                    // Keep the same editable field and its contents when changing the keyboard.
                    TabRowWithContour(
                        tabs = listOf("手机号", "邮箱"),
                        selectedTabIndex = if (emailMode) 1 else 0,
                        modifier = Modifier.fillMaxWidth(),
                        maxWidth = 448.dp,
                        onTabSelected = { index ->
                            emailMode = index == 1
                            accountFocus.requestFocus()
                            keyboard?.show()
                        },
                    )
                    LoginField(
                        icon = if (emailMode) MiuixSymbols.profileOutline else MiuixSymbols.phone,
                        value = passport,
                        placeholder = if (emailMode) "邮箱地址" else "手机号",
                        keyboardType = if (emailMode) KeyboardType.Email else KeyboardType.Phone,
                        focusRequester = accountFocus,
                        imeAction = ImeAction.Next,
                        onValueChange = onPassportChange,
                        onImeAction = { passwordFocus.requestFocus() },
                    )
                    LoginField(
                        icon = MiuixSymbols.lock,
                        value = password,
                        placeholder = "密码",
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                        focusRequester = passwordFocus,
                        onValueChange = onPasswordChange,
                        onImeAction = submit,
                    )

                    if (errorText.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                                .background(colors.error.copy(alpha = 0.12f), RoundedCornerShape(Radius.sm))
                                .padding(horizontal = Space.sm, vertical = Space.xs),
                            horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            Icon(
                                MiuixSymbols.error1, null, Modifier.padding(top = Space.xxxs).size(Control.iconSm),
                                tint = colors.error,
                            )
                            Text(errorText, fontSize = FontSize.sub, lineHeight = 20.sp, color = colors.error)
                        }
                    }

                    TextButton(
                        text = if (busy) "登录中…" else "登录",
                        modifier = Modifier.fillMaxWidth().heightIn(min = Control.loginControlHeight),
                        onClick = submit,
                        enabled = enabled,
                        colors = ButtonDefaults.textButtonColors(
                            color = colors.primary,
                            textColor = colors.onPrimary,
                            disabledColor = lerp(colors.background, colors.primary, 0.14f),
                            disabledTextColor = colors.onSurfaceVariantSummary,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(if (compact) Space.xs else Space.sm))
            TextButton(
                text = "查看隐私说明",
                onClick = {
                    focus.clearFocus()
                    keyboard?.hide()
                    onOpenPrivacy()
                },
                colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = colors.primary),
                insideMargin = PaddingValues(horizontal = Space.sm, vertical = Space.xs),
                minWidth = 0.dp,
                minHeight = Control.touch,
            )
            Text(
                text = "密码仅用于云盘登录验证，不保存到本机。\n登录令牌保存在应用私有存储中。",
                fontSize = FontSize.caption,
                lineHeight = 16.sp,
                color = colors.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.weight(1.5f))
        }
    }
}
