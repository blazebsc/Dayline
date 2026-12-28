package org.eu.blake7.dayline.core.provider.kiwi

import kotlinx.coroutines.CancellationException
import org.eu.blake7.dayline.core.model.PortalAccountList
import org.eu.blake7.dayline.core.model.School

/**
 * Portal sessions die from idleness, so background refreshers touch the portal
 * once per saved login. Live accounts stay live; dead ones become expired and a
 * live account takes over as active. Already-expired accounts are left alone.
 * Pure orchestration over [KiwiSessionClient]; shared by Android's worker and
 * iOS's BGAppRefreshTask.
 */
object SessionKeepAlive {
    suspend fun refresh(
        school: School,
        accounts: PortalAccountList,
        client: KiwiSessionClient,
    ): PortalAccountList {
        var changed = false
        val updated = accounts.accounts.map { account ->
            if (account.expired) return@map account
            try {
                client.attendanceWeek(school, account.cookies)
                account
            } catch (e: SessionExpiredException) {
                changed = true
                account.copy(expired = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Network/server hiccup, not a dead session: leave the account alone.
                account
            }
        }
        if (!changed) return accounts
        val activeStillAlive = updated.firstOrNull {
            it.id == accounts.activeId && !it.expired
        }?.id ?: updated.firstOrNull { !it.expired }?.id
        return PortalAccountList(updated, activeStillAlive)
    }
}
