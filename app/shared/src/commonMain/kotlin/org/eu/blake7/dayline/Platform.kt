package org.eu.blake7.dayline

import androidx.compose.runtime.Composable

/** True on the web build, where portal fetches ride the Cloudflare Worker proxy. */
expect fun isWebTarget(): Boolean

/** Opens a URL in the platform browser (portal access, school website links). */
@Composable
expect fun rememberOpenUrl(): (String) -> Unit

/** System back closes a pushed (non-tab) screen. No-op where back means "leave". */
@Composable
expect fun BackPressHandler(enabled: Boolean = true, onBack: () -> Unit)

/**
 * Hand a downloaded school document (a report PDF) to the platform's viewer.
 * The bytes were fetched with the portal session; write them somewhere the
 * platform viewer can read and open them.
 */
expect fun openDocument(name: String, bytes: ByteArray)
