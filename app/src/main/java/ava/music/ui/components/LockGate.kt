package ava.music.ui.components

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.ui.AppViewModel
import ava.music.ui.theme.LocalAvaExtras

/** Persian biometric prompt with PIN fallback. */
fun biometricUnlock(activity: FragmentActivity, onSuccess: () -> Unit, onUsePin: () -> Unit) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity, executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onSuccess() }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                ) onUsePin()
            }
        },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("باز کردن فهرست خصوصی")
        .setSubtitle("اثر انگشت یا چهره خود را تأیید کنید")
        .setNegativeButtonText("ورود با رمز")
        .build()
    runCatching { prompt.authenticate(info) }.onFailure { onUsePin() }
}

fun canUseBiometric(activity: FragmentActivity): Boolean =
    BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

/** Enter the app PIN. */
@Composable
fun PinEntryDialog(vm: AppViewModel, onUnlocked: () -> Unit, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    AvaDialog(
        onDismiss = onDismiss,
        title = "رمز فهرست‌های خصوصی",
        confirmText = "باز کردن",
        onConfirm = {
            if (vm.lock.verifyPin(pin)) { vm.lock.unlock(); onUnlocked() }
            else error = true
        },
        dismissText = "انصراف",
    ) {
        Column {
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter(Char::isDigit).take(8); error = false },
                singleLine = true,
                label = { Text("رمز (عدد)") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (error) {
                Spacer(Modifier.height(6.dp))
                Text("رمز درست نیست", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Create (or change) the app PIN — entered twice. Hashed, never backed up. */
@Composable
fun PinCreateDialog(vm: AppViewModel, onCreated: () -> Unit, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AvaDialog(
        onDismiss = onDismiss,
        title = if (vm.lock.hasPin()) "تغییر رمز خصوصی" else "ساخت رمز خصوصی",
        confirmText = "ذخیره رمز",
        onConfirm = {
            when {
                pin.length < 4 -> error = "رمز باید حداقل ۴ رقم باشد"
                pin != repeat -> error = "دو رمز یکسان نیستند"
                else -> { vm.lock.setPin(pin); vm.notify("رمز ذخیره شد"); onCreated() }
            }
        },
        dismissText = "انصراف",
    ) {
        Column {
            Text(
                "این رمز فقط روی همین گوشی و به‌صورت درهم‌سازی‌شده نگه داشته می‌شود؛ در پشتیبان‌گیری ذخیره نمی‌شود.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter(Char::isDigit).take(8); error = null },
                singleLine = true,
                label = { Text("رمز (حداقل ۴ رقم)") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = repeat,
                onValueChange = { repeat = it.filter(Char::isDigit).take(8); error = null },
                singleLine = true,
                label = { Text("تکرار رمز") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Full lock gate shown instead of a private playlist's content. */
@Composable
fun LockGate(vm: AppViewModel, activity: FragmentActivity, onUnlocked: () -> Unit) {
    val extras = LocalAvaExtras.current
    var showPin by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().height(360.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        GradientIconBadge(Icons.Rounded.Lock, size = 84.dp, corner = 26.dp)
        Spacer(Modifier.height(18.dp))
        Text("این فهرست خصوصی است", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "آهنگ‌ها، کاور و تعداد پنهان‌اند. برای دیدن، قفل را باز کنید؛ پس از ۲ دقیقه یا خروج از برنامه دوباره قفل می‌شود.",
            style = MaterialTheme.typography.bodyMedium, color = extras.textDim, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        if (!vm.lock.hasPin()) {
            GradientButton("ساخت رمز و باز کردن", { showCreate = true }, icon = Icons.Rounded.Password)
        } else {
            val bioOn by vm.lock.biometricEnabled.collectAsStateWithLifecycle()
            if (bioOn && canUseBiometric(activity)) {
                GradientButton("باز کردن با اثر انگشت", {
                    biometricUnlock(activity, onSuccess = { vm.lock.unlock(); onUnlocked() }, onUsePin = { showPin = true })
                }, icon = Icons.Rounded.Fingerprint)
                Spacer(Modifier.height(10.dp))
            }
            GradientButton("ورود با رمز", { showPin = true }, icon = Icons.Rounded.Password)
        }
    }
    if (showPin) PinEntryDialog(vm, onUnlocked = { showPin = false; onUnlocked() }, onDismiss = { showPin = false })
    if (showCreate) PinCreateDialog(vm, onCreated = {
        showCreate = false
        vm.lock.unlock()
        onUnlocked()
    }, onDismiss = { showCreate = false })
}
