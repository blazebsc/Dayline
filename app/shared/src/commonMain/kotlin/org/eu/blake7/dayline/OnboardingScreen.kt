package org.eu.blake7.dayline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.model.School

/** Human-readable description of what the probe found at a school. */
fun providerDescription(school: School): String = when (school.providerType) {
    ProviderType.KAMAR_WS ->
        "KAMAR web services detected. Sign in with your portal account for your full data."
    ProviderType.PUBLIC_FEED ->
        "Public notices feed detected. Daily notices work without signing in."
    ProviderType.PORTAL_ONLY ->
        "No open API found at this address. Dayline will keep a quick link to the portal."
}

@Composable
fun OnboardingScreen(model: AppModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Column(Modifier.widthIn(max = 480.dp)) {
            when (model.onboardingStep) {
                OnboardingStep.EnterSchool -> EnterSchoolStep(model)
                OnboardingStep.Account -> AccountStep(model)
                OnboardingStep.Done -> {}
            }
        }
    }
}

@Composable
private fun EnterSchoolStep(model: AppModel) {
    var url by rememberSaveable { mutableStateOf("") }

    Text("Dayline", style = MaterialTheme.typography.displayLarge)
    Text(
        "Your school day, in one place.",
        style = MaterialTheme.typography.titleMedium,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        "Start by entering your school's portal address.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(24.dp))

    OutlinedTextField(
        value = url,
        onValueChange = { url = it },
        label = { Text("School portal URL") },
        placeholder = { Text("freyberg.school.kiwi") },
        supportingText = { Text("Example: freyberg.school.kiwi or portal.your.school.nz") },
        singleLine = true,
        enabled = model.probeState != ProbeState.Probing,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(16.dp))

    when (val state = model.probeState) {
        is ProbeState.Error -> {
            Text(
                state.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(16.dp))
        }
        ProbeState.Probing -> {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
        }
        else -> {}
    }

    val draft = model.draftSchool
    if (model.probeState is ProbeState.Done && draft != null) {
        PanelCard(fill = MaterialTheme.colorScheme.primaryContainer) {
            Column(Modifier.padding(16.dp)) {
                Text(draft.name, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    draft.portalUrl.removePrefix("https://"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    providerDescription(draft),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { model.editSchoolUrl() }) {
                Text("Change address")
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = { model.confirmSchool() }) { Text("Continue") }
        }
    } else {
        Button(
            onClick = { model.probeSchool(url) },
            enabled = url.isNotBlank() && model.probeState != ProbeState.Probing,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Find my school") }
    }
}

@Composable
private fun AccountStep(model: AppModel) {
    Text("Connect your portal", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(8.dp))
    Text(
        "Sign in with your school portal account to load your notices and school data. " +
            "You can also do this later from the More tab.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(24.dp))

    SignInCard(model, expanded = true)

    Spacer(Modifier.height(24.dp))
    Button(
        onClick = { model.completeOnboarding() },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (model.isSignedIn) "Open Dayline" else "Continue without signing in")
    }
}

/**
 * Account card on the More screen and in onboarding. KAMAR schools take a username
 * and password; school.kiwi portals connect through the portal's own login window.
 */
@Composable
fun SignInCard(model: AppModel, expanded: Boolean) {
    val school = model.school ?: return

    PanelCard {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (school.providerType == ProviderType.KAMAR_WS) "Portal sign in" else "Portal account",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    model.isSignedIn -> "Connected"
                    school.providerType == ProviderType.KAMAR_WS ->
                        if (isWebTarget()) {
                            "On the web your credentials pass through this site's proxy " +
                                "to the school's own server over HTTPS, and are kept only " +
                                "in this tab. Only sign in here if you trust this deployment."
                        } else {
                            "Your credentials go straight to the school's own server over HTTPS. " +
                                "On this platform they are never written to disk."
                        }
                    else ->
                        "Dayline opens the portal's own sign-in page in a secure window. " +
                            "Your password stays in that window; only the resulting session is kept."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (expanded && !model.isSignedIn && school.providerType == ProviderType.KAMAR_WS) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = model.username,
                    onValueChange = { model.username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = model.password,
                    onValueChange = { model.password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { model.signIn() },
                    enabled = model.username.isNotBlank() && model.password.isNotBlank() &&
                        model.signInState != SignInState.Working,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (model.signInState == SignInState.Working) {
                        CircularProgressIndicator(Modifier.size(18.dp))
                    } else {
                        Text("Sign in")
                    }
                }
            }
            if (expanded && !model.isSignedIn && school.providerType == ProviderType.PUBLIC_FEED) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { model.openPortalLogin() },
                    enabled = model.signInState != SignInState.Working,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (model.signInState == SignInState.Working) {
                        CircularProgressIndicator(Modifier.size(18.dp))
                    } else {
                        Text("Connect portal")
                    }
                }
            }
            (model.signInState as? SignInState.Error)?.let {
                Spacer(Modifier.height(8.dp))
                Text(it.message, color = MaterialTheme.colorScheme.error)
            }
            if (model.isSignedIn) {
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { model.signOut() }) { Text("Sign out") }
            }
        }
    }

}

@Composable
fun ConfirmResetDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change school?") },
        text = { Text("This erases all locally stored Dayline data, including saved credentials.") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Erase and continue", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}



/*y
Have you ever played Blox Fruits with your life on the line? While having a BUNCH of mangoes. well, this is called dark mango psychology. Because these mangoes, they are DARK.
 */
