
package com.restpro.caller.sync

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.restpro.caller.service.RestProCallScreeningService
import com.restpro.caller.service.RestProTransferNotificationService

data class PermissionHealth(
    val hasCallScreeningRole: Boolean,
    val hasReadContactsPermission: Boolean,
    val hasNotificationAccess: Boolean,
    val isBatteryUnrestricted: Boolean,
    val callScreeningRoleAvailable: Boolean,
    val screeningServiceDeclared: Boolean,
    val screeningServiceExported: Boolean,
    val screeningServicePermission: String
) {
    fun missingForConfig(
        callsEnabled: Boolean,
        transfersEnabled: Boolean
    ): List<String> {
        val missing = mutableListOf<String>()

        if (callsEnabled && !hasCallScreeningRole) {
            missing.add("دور مراقبة المكالمات (Call Screening)")
        }

        if (callsEnabled && !hasReadContactsPermission) {
            missing.add("صلاحية السماح باستقبال المكالمات من كل الأرقام")
        }

        if (transfersEnabled && !hasNotificationAccess) {
            missing.add("صلاحية الوصول للإشعارات (Notification Access)")
        }

        return missing
    }
}

object PermissionStatusHelper {

    fun check(context: Context): PermissionHealth {
        val roleManager = context.getSystemService(RoleManager::class.java)

        val roleAvailable = runCatching {
            roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true
        }.getOrDefault(false)

        val hasScreeningRole = runCatching {
            roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        }.getOrDefault(false)

        val hasContactsPermission =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED

        val screeningComponent = ComponentName(
            context,
            RestProCallScreeningService::class.java
        )

        val screeningServiceInfo = runCatching {
            context.packageManager.getServiceInfo(
                screeningComponent,
                PackageManager.GET_META_DATA
            )
        }.getOrNull()

        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()

        val expectedComponent = ComponentName(
            context,
            RestProTransferNotificationService::class.java
        )

        val hasNotifAccess =
            enabledListeners.contains(expectedComponent.flattenToString()) ||
            enabledListeners.contains(expectedComponent.flattenToShortString())

        val powerManager = context.getSystemService(PowerManager::class.java)

        val unrestricted =
            powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true

        return PermissionHealth(
            hasCallScreeningRole = hasScreeningRole,
            hasReadContactsPermission = hasContactsPermission,
            hasNotificationAccess = hasNotifAccess,
            isBatteryUnrestricted = unrestricted,
            callScreeningRoleAvailable = roleAvailable,
            screeningServiceDeclared = screeningServiceInfo != null,
            screeningServiceExported = screeningServiceInfo?.exported == true,
            screeningServicePermission = screeningServiceInfo?.permission.orEmpty()
        )
    }
}
