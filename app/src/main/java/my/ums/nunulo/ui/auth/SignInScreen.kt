package my.ums.nunulo.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.theme.NunuColors

// Sign-in / create-account screen (one screen, two modes). Signing in is optional: the library works without it.
// The form state and the calls to Supabase Auth live in SignInViewModel.

/** Shows the sign-in form, or the create-account form when [SignInViewModel.isRegister] is true. */
@Composable
fun SignInScreen(vm: SignInViewModel, onSignedIn: () -> Unit, onBack: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader(if (vm.isRegister) "Create account" else "Welcome back", onBack = onBack)
        Text(
            "Sign in to log sightings and earn points. You can browse the library without an account.",
            color = NunuColors.TextSecondary, fontSize = 15.sp,
        )
        if (vm.isRegister) {
            OutlinedTextField(
                vm.displayName, { vm.displayName = it }, label = { Text("Your name") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
        }
        OutlinedTextField(
            vm.email, { vm.email = it }, label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
        )
        // Dots instead of letters, and a password keyboard (no suggestions / autocorrect).
        OutlinedTextField(
            vm.password, { vm.password = it }, label = { Text("Password") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
        )

        vm.error?.let { Text(it, color = NunuColors.Danger, fontSize = 14.sp) }
        vm.info?.let { Text(it, color = NunuColors.Success, fontSize = 14.sp) }

        PrimaryButton(
            text = when {
                vm.busy -> "Please wait…"
                vm.isRegister -> "Create account"
                else -> "Sign in"
            },
            onClick = { vm.submit(onSignedIn) },
            enabled = !vm.busy,
        )
        if (!vm.isRegister) {
            TextButton(onClick = vm::forgotPassword, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) {
                Text("Forgot password?")
            }
        }
        TextButton(onClick = vm::toggleMode, modifier = Modifier.fillMaxWidth()) {
            Text(if (vm.isRegister) "I already have an account" else "Create an account")
        }
        Callout(
            Icons.Filled.Info, null,
            "Your role (citizen scientist, expert or admin) comes from your account. It is not chosen here.",
            NunuColors.InfoSoft, NunuColors.Info,
        )
    }
}
