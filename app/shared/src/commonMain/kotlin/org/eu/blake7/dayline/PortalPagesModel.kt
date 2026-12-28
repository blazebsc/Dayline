package org.eu.blake7.dayline

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.eu.blake7.dayline.core.model.AbsenceForm
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.NceaResultSection
import org.eu.blake7.dayline.core.model.PortalBlock
import org.eu.blake7.dayline.core.model.PortalFormPage
import org.eu.blake7.dayline.core.model.School
import org.eu.blake7.dayline.core.provider.kiwi.KiwiSessionClient
import org.eu.blake7.dayline.core.provider.kiwi.SessionExpiredException
import org.eu.blake7.dayline.core.storage.SchoolStore

/**
 * Portal pages opened over the shell: generic tables, forms, the absence form,
 * report downloads and the results history. AppModel inherits this, so screens
 * read model.portalPage etc. exactly as before.
 */
abstract class PortalPagesModel(
    protected val kiwi: KiwiSessionClient,
    protected val store: SchoolStore,
    protected val scope: CoroutineScope,
) {
    abstract val school: School?
    abstract val webSession: CookieSession?
    /** Whether any login is saved (decides the no-session error wording). */
    protected abstract val hasAnyAccount: Boolean
    abstract val results: List<NceaResultSection>
    protected abstract fun sessionExpired(schoolId: String)

    // ---- portal pages rendered natively -----------------------------------------

    /** A portal page opened over the shell: generic tables or the absence form. */
    sealed interface PortalPage {
        data class Tables(val title: String, val path: String) : PortalPage
        data class Form(val title: String, val path: String) : PortalPage
        data object Absence : PortalPage
    }

    var portalPage by mutableStateOf<PortalPage?>(null)
        private set
    var portalBlocks by mutableStateOf<List<PortalBlock>>(emptyList())
        private set
    var portalBlocksState by mutableStateOf<LoadState>(LoadState.Idle)
        private set

    fun openPortalPage(page: PortalPage) {
        portalPage = page
        when (page) {
            is PortalPage.Tables -> loadPortalBlocks(page.path)
            is PortalPage.Form -> loadPortalFormPage(page.path)
            PortalPage.Absence -> loadAbsenceForm()
        }
    }

    fun closePortalPage() {
        portalPage = null
        portalBlocks = emptyList()
        portalBlocksState = LoadState.Idle
        absenceForm = null
        absenceState = LoadState.Idle
        absenceSubmitState = LoadState.Idle
        portalFormPage = null
        portalSubmitState = LoadState.Idle
    }

    /** A form page's intro blocks plus its parsed form (null when the page has none). */
    var portalFormPage by mutableStateOf<PortalFormPage?>(null)
        private set
    var portalSubmitState by mutableStateOf<LoadState>(LoadState.Idle)
        private set

    /** Shown when a page is opened with no live login: expired session, or never signed in. */
    private fun sessionGoneError(): LoadState.Error = LoadState.Error(
        if (hasAnyAccount) "Portal session expired." else "Sign in on the More tab to load this page.",
        expired = true,
    )

    private fun loadPortalFormPage(path: String) {
        val s = school ?: return
        val cookieSession = webSession ?: run {
            portalBlocksState = sessionGoneError()
            return
        }
        scope.launch {
            portalBlocksState = LoadState.Loading
            portalBlocksState = try {
                portalFormPage = kiwi.portalFormPage(s, cookieSession, path)
                LoadState.Ready
            } catch (e: SessionExpiredException) {
                sessionExpired(s.id)
                LoadState.Error("Portal session expired.", expired = true)
            } catch (e: Exception) {
                LoadState.Error("Could not load that page (" + (e::class.simpleName ?: "error") + ")")
            }
        }
    }

    /** Replay a portal form with the values as left on screen, fields untouched included. */
    fun submitPortalForm(values: Map<String, String>) {
        val s = school ?: return
        val cookieSession = webSession ?: return
        val form = portalFormPage?.form ?: return
        scope.launch {
            portalSubmitState = LoadState.Loading
            portalSubmitState = try {
                if (kiwi.submitPortalForm(s, cookieSession, form, values)) {
                    LoadState.Ready
                } else {
                    LoadState.Error("The portal did not confirm that. Nothing may have changed; check the portal.")
                }
            } catch (e: SessionExpiredException) {
                sessionExpired(s.id)
                LoadState.Error("Portal session expired.", expired = true)
            } catch (e: Exception) {
                LoadState.Error("Could not submit (" + (e::class.simpleName ?: "error") + ")")
            }
        }
    }

    private fun loadPortalBlocks(path: String) {
        val s = school ?: return
        val cookieSession = webSession ?: run {
            portalBlocksState = sessionGoneError()
            return
        }
        scope.launch {
            portalBlocksState = LoadState.Loading
            portalBlocksState = try {
                portalBlocks = kiwi.portalBlocks(s, cookieSession, path)
                LoadState.Ready
            } catch (e: SessionExpiredException) {
                sessionExpired(s.id)
                LoadState.Error("Portal session expired.", expired = true)
            } catch (e: Exception) {
                LoadState.Error("Could not load that page (" + (e::class.simpleName ?: "error") + ")")
            }
        }
    }

    var absenceForm by mutableStateOf<AbsenceForm?>(null)
        private set
    var absenceState by mutableStateOf<LoadState>(LoadState.Idle)
        private set
    var absenceSubmitState by mutableStateOf<LoadState>(LoadState.Idle)
        private set
    var openingDocument by mutableStateOf<String?>(null)
        private set

    private fun loadAbsenceForm() {
        val s = school ?: return
        val cookieSession = webSession ?: run {
            absenceState = sessionGoneError()
            return
        }
        scope.launch {
            absenceState = LoadState.Loading
            absenceState = try {
                absenceForm = kiwi.absenceForm(s, cookieSession)
                LoadState.Ready
            } catch (e: SessionExpiredException) {
                sessionExpired(s.id)
                LoadState.Error("Portal session expired.", expired = true)
            } catch (e: Exception) {
                LoadState.Error("Could not load the absence form (" + (e::class.simpleName ?: "error") + ")")
            }
        }
    }

    /** Submitting talks to the school exactly as the portal does: a real report. */
    fun submitAbsence(day: String, type: String, reason: String, name: String) {
        val s = school ?: return
        val cookieSession = webSession ?: return
        val form = absenceForm ?: return
        scope.launch {
            absenceSubmitState = LoadState.Loading
            absenceSubmitState = try {
                if (kiwi.submitAbsence(s, cookieSession, form, day, type, reason, name)) {
                    LoadState.Ready
                } else {
                    LoadState.Error("The portal did not confirm the report. Check the portal or try again.")
                }
            } catch (e: SessionExpiredException) {
                sessionExpired(s.id)
                LoadState.Error("Portal session expired.", expired = true)
            } catch (e: Exception) {
                LoadState.Error("Could not submit (" + (e::class.simpleName ?: "error") + ")")
            }
        }
    }

    /** Fetch a school document (report PDF) and hand it to the platform viewer. */
    fun downloadDocument(href: String, name: String) {
        val s = school ?: return
        val cookieSession = webSession ?: return
        scope.launch {
            openingDocument = href
            try {
                openDocument(name, kiwi.documentBytes(s, cookieSession, href))
            } catch (e: Exception) {
                println("Dayline document failed: ${e::class.simpleName}: ${e.message}")
            }
            openingDocument = null
        }
    }

    // ---- all results -------------------------------------------------------------

    /** The Results screen's scope: this year's sections or the whole history. */
    var showAllResults by mutableStateOf(false)
    var allResults by mutableStateOf<List<NceaResultSection>>(emptyList())
        private set
    var allResultsState by mutableStateOf<LoadState>(LoadState.Idle)
        private set

    val displayResults: List<NceaResultSection>
        get() = if (showAllResults) allResults else results

    /** Drop cached all-years results when the active account/child changes. */
    fun clearAllResults() {
        showAllResults = false
        allResults = emptyList()
        allResultsState = LoadState.Idle
    }

    fun setAllResults(all: Boolean) {
        showAllResults = all
        if (all && allResults.isEmpty() && allResultsState != LoadState.Loading) {
            val s = school ?: return
            val cookieSession = webSession ?: run {
                allResultsState = sessionGoneError()
                return
            }
            scope.launch {
                allResultsState = LoadState.Loading
                allResultsState = try {
                    allResults = kiwi.allResults(s, cookieSession)
                    LoadState.Ready
                } catch (e: SessionExpiredException) {
                    sessionExpired(s.id)
                    LoadState.Error("Portal session expired.", expired = true)
                } catch (e: Exception) {
                    LoadState.Error("Could not load all results")
                }
            }
        }
    }


}
