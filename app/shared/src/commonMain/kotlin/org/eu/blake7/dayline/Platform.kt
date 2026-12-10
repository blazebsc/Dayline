package org.eu.blake7.dayline

import androidx.compose.runtime.Composable

/** Opens a URL in the platform browser (portal access, school website links). */
@Composable
expect fun rememberOpenUrl(): (String) -> Unit

/** System back closes a pushed (non-tab) screen. No-op where back means "leave". */
@Composable
expect fun BackPressHandler(enabled: Boolean = true, onBack: () -> Unit)
