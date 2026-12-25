
package com.restpro.caller.sync

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.restpro.caller.service.RestProCallScreeningService
import com.restpro.caller.service.RestProTransferNotificationService

data class PermissionHealth(
    val hasCallScreeningRole: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val isBatteryUnrestricted: Boolean = false,
    val callScreeningRoleAvailable: Boolean = false,
    val callScreeningServiceDeclared: Boolean = false,
    val callScreeningServiceExported: Boolean = false,
    val callScreeningServicePermission: String = ""
) {
    // توافق مع الاستدعاء القديم الموجود في MainViewModel
    constructor(
        hasDialerRole: Boolean,
        hasNotificationAccess: Boolean,
        isBatteryUnrestricted: Boolean,
        dialerRoleAvailable: Boolean,
        inCallServiceDeclared: Boolean,
        inCallServiceExported: Boolean,
        inCallServicePermission: String
    ) : this(
        hasCallScreeningRole = hasDialerRole,
        hasContactsPermission = false,
        hasNotificationAccess = hasNotificationAccess,
        isBatteryUnrestricted = isBatteryUnrestricted,
        callScreeningRoleAvailable = dialerRoleAvailable,
        callScreeningServiceDeclared = inCallServiceDeclared,
        callScreeningServiceExported = inCallServiceExported,
        callScreeningServicePermission = inCallServicePermission
    )

    fun missingForConfig(
        callsEnabled: Boolean,
        transfersEnabled: Boolean
    ): List<String> {
        val missing = mutableListOf<String>()

        if (callsEnabled && !hasCallScreeningRole) {
            missing.add("دور فحص المكالمات (Call Screening)")
        }

        if (callsEnabled && !hasContactsPermission) {
            missing.add("صلاحية استقبال مكالمات الأرقام المسجلة (READ_CONTACTS)")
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

        val roleAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true
            }.getOrDefault(false)
        } else {
            false
        }

        val hasRole = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
            }.getOrDefault(false)
        } else {
            false
        }

        val component = ComponentName(
            context,
            RestProCallScreeningService::class.java
        )

        val serviceInfo = runCatching {
            context.packageManager.getServiceInfo(
                component,
                PackageManager.GET_META_DATA
            )
        }.getOrNull()

        val hasContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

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
            hasCallScreeningRole = hasRole,
            hasContactsPermission = hasContacts,
            hasNotificationAccess = hasNotifAccess,
            isBatteryUnrestricted = unrestricted,
            callScreeningRoleAvailable = roleAvailable,
            callScreeningServiceDeclared = serviceInfo != null,
            callScreeningServiceExported = serviceInfo?.exported == true,
            callScreeningServicePermission = serviceInfo?.permission.orEmpty()
        )
    }
}
