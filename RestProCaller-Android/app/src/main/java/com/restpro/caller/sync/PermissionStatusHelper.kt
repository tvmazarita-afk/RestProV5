package com.restpro.caller.sync

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import com.restpro.caller.service.RestProTransferNotificationService

data class PermissionHealth(
    val hasDialerRole: Boolean,
    val hasNotificationAccess: Boolean,
    val isBatteryUnrestricted: Boolean,
    val dialerRoleAvailable: Boolean,
    val inCallServiceDeclared: Boolean,
    val inCallServiceExported: Boolean,
    val inCallServicePermission: String
) {
    fun missingForConfig(callsEnabled: Boolean, transfersEnabled: Boolean): List<String> {
        val missing = mutableListOf<String>()
        if (callsEnabled && !hasDialerRole) {
            missing.add("تطبيق الهاتف الافتراضي (Default Dialer Role)")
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
            roleManager?.isRoleAvailable(RoleManager.ROLE_DIALER) == true
        }.getOrDefault(false)
        val hasDialer = runCatching {
            roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        }.getOrDefault(false)

        val inCallComponent = ComponentName(
            context,
            com.restpro.caller.service.RestProInCallService::class.java
        )
        val inCallServiceInfo = runCatching {
            context.packageManager.getServiceInfo(inCallComponent, PackageManager.GET_META_DATA)
        }.getOrNull()

        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        val expectedComponent = ComponentName(context, RestProTransferNotificationService::class.java)
        val hasNotifAccess = enabledListeners.contains(expectedComponent.flattenToString()) ||
            enabledListeners.contains(expectedComponent.flattenToShortString())

        val powerManager = context.getSystemService(PowerManager::class.java)
        val unrestricted = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true

        return PermissionHealth(
            hasDialerRole = hasDialer,
            hasNotificationAccess = hasNotifAccess,
            isBatteryUnrestricted = unrestricted,
            dialerRoleAvailable = roleAvailable,
            inCallServiceDeclared = inCallServiceInfo != null,
            inCallServiceExported = inCallServiceInfo?.exported == true,
            inCallServicePermission = inCallServiceInfo?.permission.orEmpty()
        )
    }
}
