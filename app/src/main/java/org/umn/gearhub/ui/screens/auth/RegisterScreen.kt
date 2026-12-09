package org.umn.gearhub.ui.screens.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import org.umn.gearhub.ui.components.AuthButton
import org.umn.gearhub.ui.components.AuthScaffold
import org.umn.gearhub.ui.components.AuthSwitchPrompt
import org.umn.gearhub.ui.components.AuthTextField
import org.umn.gearhub.ui.theme.GearHubTheme
import org.umn.gearhub.util.AuthValidator

@Composable
fun RegisterScreen(
    onSignUp: suspend (name: String, email: String, password: String) -> Result<Unit>,
    onRegisterSuccess: () -> Unit,
    onLoginClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var nameTouched by rememberSaveable { mutableStateOf(false) }
    var emailTouched by rememberSaveable { mutableStateOf(false) }
    var passwordTouched by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    var isLoading by rememberSaveable { mutableStateOf(false) }
    var registerError by rememberSaveable { mutableStateOf<String?>(null) }

    val nameError = AuthValidator.validateName(name)
    val emailError = AuthValidator.validateEmail(email)
    val passwordError = AuthValidator.validatePassword(password)
    val isValid = nameError == null && emailError == null && passwordError == null

    LaunchedEffect(isLoading) {
        if (isLoading) {
            onSignUp(name, email, password)
                .onSuccess { onRegisterSuccess() }
                .onFailure {
                    registerError = it.message
                    isLoading = false
                }
        }
    }

    val submit = {
        submitted = true
        if (isValid && !isLoading) {
            registerError = null
            isLoading = true
        }
    }

    AuthScaffold(
        title = "Daftar",
        modifier = modifier,
        fields = {
            AuthTextField(
                label = "Nama lengkap",
                value = name,
                onValueChange = {
                    name = it
                    nameTouched = true
                },
                placeholder = "Sesuai KTM",
                errorMessage = if (nameTouched || submitted) nameError else null,
                keyboardType = KeyboardType.Text,
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            )
            AuthTextField(
                label = "Email kampus",
                value = email,
                onValueChange = {
                    email = it
                    emailTouched = true
                    registerError = null
                },
                placeholder = "nama@kampus.ac.id",
                errorMessage = (if (emailTouched || submitted) emailError else null) ?: registerError,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            )
            AuthTextField(
                label = "Password",
                value = password,
                onValueChange = {
                    password = it
                    passwordTouched = true
                },
                placeholder = "Minimal 8 karakter",
                errorMessage = if (passwordTouched || submitted) passwordError else null,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                isPassword = true,
                onDone = submit
            )
        },
        actions = {
            AuthButton(
                text = "Daftar",
                isLoading = isLoading,
                enabled = isValid,
                onClick = submit
            )
            AuthSwitchPrompt(
                prompt = "Sudah punya akun?",
                action = "Login",
                onClick = onLoginClick
            )
        }
    )
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun RegisterScreenPreview() {
    GearHubTheme {
        RegisterScreen(
            onSignUp = { _, _, _ -> Result.success(Unit) },
            onRegisterSuccess = {},
            onLoginClick = {}
        )
    }
}