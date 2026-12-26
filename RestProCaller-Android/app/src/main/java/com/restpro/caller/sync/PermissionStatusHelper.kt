
package com.restpro.caller.sync

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.restpro.caller.service.RestProCallScreeningService

data class PermissionHealth(
    val hasCallScreeningRole: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val isBatteryUnrestricted: Boolean = false,
    val callScreeningRoleAvailable: Boolean = false,
    val callScreeningServiceDeclared: Boolean = false,
    val callScreeningServiceExported: Boolean = false,
    val callScreeningServicePermission: String = ""
) {
    // توافق مؤقت مع الاستدعاءات القديمة.
    val hasNotificationAccess: Boolean = false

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
            missing.add("تفعيل فحص المكالمات الواردة")
        }

        if (callsEnabled && !hasContactsPermission) {
            missing.add("صلاحية استقبال مكالمات الأرقام المسجلة")
        }

        // التحويلات غير مدعومة في RestPro Caller.
        return missing
    }
}

object PermissionStatusHelper {

    fun check(context: Context): PermissionHealth {
        val roleManager = context.getSystemService(RoleManager::class.java)

        val roleAvailable =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    roleManager?.isRoleAvailable(
                        RoleManager.ROLE_CALL_SCREENING
                    ) == true
                }.getOrDefault(false)
            } else {
                false
            }

        val hasRole =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    roleManager?.isRoleHeld(
                        RoleManager.ROLE_CALL_SCREENING
                    ) == true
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

        val powerManager =
            context.getSystemService(PowerManager::class.java)

        val unrestricted =
            powerManager?.isIgnoringBatteryOptimizations(
                context.packageName
            ) == true

        return PermissionHealth(
            hasCallScreeningRole = hasRole,
            hasContactsPermission = hasContacts,
            isBatteryUnrestricted = unrestricted,
            callScreeningRoleAvailable = roleAvailable,
            callScreeningServiceDeclared = serviceInfo != null,
            callScreeningServiceExported = serviceInfo?.exported == true,
            callScreeningServicePermission = serviceInfo?.permission.orEmpty()
        )
    }
}
