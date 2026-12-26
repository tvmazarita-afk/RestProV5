
package com.restpro.caller.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.restpro.caller.R
import com.restpro.caller.network.DiscoveredRestProServer
import com.restpro.caller.ui.theme.BrandConfig
import com.restpro.caller.ui.theme.RestProCallerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        setContent {
            RestProCallerTheme {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl
                ) {
                    val state by viewModel.uiState.collectAsState()
                    val discovered by viewModel.discoveredServers.collectAsState()

                    val lifecycleOwner = LocalLifecycleOwner.current

                    DisposableEffect(lifecycleOwner) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_RESUME) {
                                viewModel.refreshAllState(triggerSync = false)
                            }
                        }

                        lifecycleOwner.lifecycle.addObserver(observer)

                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                        }
                    }

                    val roleLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.StartActivityForResult()
                    ) {
                        viewModel.refreshAllState(triggerSync = false)
                    }

                    val contactsPermLauncher =
                        rememberLauncherForActivityResult(
                            ActivityResultContracts.RequestPermission()
                        ) {
                            viewModel.refreshAllState(triggerSync = false)
                        }

                    val requestCallScreeningRole: () -> Unit = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val roleManager =
                                getSystemService(RoleManager::class.java)

                            if (
                                roleManager != null &&
                                roleManager.isRoleAvailable(
                                    RoleManager.ROLE_CALL_SCREENING
                                )
                            ) {
                                roleLauncher.launch(
                                    roleManager.createRequestRoleIntent(
                                        RoleManager.ROLE_CALL_SCREENING
                                    )
                                )
                            }
                        }
                    }

                    val requestContactsPermission: () -> Unit = {
                        if (
                            checkSelfPermission(
                                Manifest.permission.READ_CONTACTS
                            ) == PackageManager.PERMISSION_GRANTED
                        ) {
                            viewModel.refreshAllState(
                                triggerSync = false
                            )
                        } else {
                            contactsPermLauncher.launch(
                                Manifest.permission.READ_CONTACTS
                            )
                        }
                    }

                    val openBatterySettings: () -> Unit = {
                        val intent = Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                        ).apply {
                            data = Uri.parse("package:$packageName")
                        }

                        runCatching {
                            startActivity(intent)
                        }.onFailure {
                            startActivity(
                                Intent(
                                    Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
                                )
                            )
                        }
                    }

                    Scaffold(
                        containerColor = BrandConfig.Background
                    ) { padding ->

                        if (state.pairing == null) {
                            FirstRunSetupScreen(
                                modifier = Modifier.padding(padding),
                                state = state,
                                discovered = discovered,
                                onRequestCallScreeningRole =
                                    requestCallScreeningRole,
                                onRequestContactsPermission =
                                    requestContactsPermission,
                                onOpenBatterySettings =
                                    openBatterySettings,
                                onNextToPairing =
                                    viewModel::moveToPairingStep,
                                onBackToPermissions =
                                    viewModel::backToPermissionsStep,
                                onSelectServer =
                                    viewModel::selectDiscoveredServer,
                                onHostChange =
                                    viewModel::updateManualHost,
                                onLabelChange =
                                    viewModel::updateDeviceLabel,
                                onCodeChange =
                                    viewModel::updatePairingCode,
                                onInitiate =
                                    viewModel::initiatePairing,
                                onConfirm =
                                    viewModel::confirmVerificationCode
                            )
                        } else {
                            ConnectedScreen(
                                modifier = Modifier.padding(padding)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectedScreen(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "متصل",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = BrandConfig.Success
        )
    }
}

@Composable
private fun BrandLogoBadge() {
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(BrandConfig.Primary),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(
                id = R.drawable.ic_restpro_logo
            ),
            contentDescription = BrandConfig.APP_TITLE,
            modifier = Modifier.size(44.dp)
        )
    }
}

@Composable
private fun FirstRunSetupScreen(
    modifier: Modifier,
    state: MainUiState,
    discovered: List<DiscoveredRestProServer>,
    onRequestCallScreeningRole: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onNextToPairing: () -> Unit,
    onBackToPermissions: () -> Unit,
    onSelectServer: (DiscoveredRestProServer) -> Unit,
    onHostChange: (String) -> Unit,
    onLabelChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onInitiate: () -> Unit,
    onConfirm: (Boolean) -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BrandLogoBadge()

            Column {
                Text(
                    BrandConfig.APP_TITLE,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    if (state.setupStep == SetupStep.PERMISSIONS)
                        "الخطوة 1 من 2: تجهيز التطبيق"
                    else
                        "الخطوة 2 من 2: الربط بكمبيوتر RestPro",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandConfig.OnSurfaceMuted
                )
            }
        }

        state.errorMessage?.let {
            Text(
                it,
                color = BrandConfig.Error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        state.statusMessage?.let {
            Text(
                it,
                color = BrandConfig.Primary,
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (state.setupStep == SetupStep.PERMISSIONS) {

            PermissionStepCard(
                title = "1. استقبال المكالمات",
                description = "السماح لخدمة RestPro باستقبال رقم المكالمة الواردة. تطبيق الهاتف الأصلي يظل مسؤولًا عن الرنين والرد والرفض.",
                granted = state.permissionHealth.hasCallScreeningRole,
                actionLabel = "تفعيل خدمة استقبال المكالمات",
                onAction = onRequestCallScreeningRole
            )

            PermissionStepCard(
                title = "2. استقبال مكالمات الأرقام المسجلة",
                description = "يتطلب Android هذه الصلاحية حتى تصل أحداث المكالمات من الأرقام الموجودة في جهات الاتصال. لا يقرأ RestPro أسماء جهات الاتصال ولا يستخدمها.",
                granted = state.permissionHealth.hasContactsPermission,
                actionLabel = "السماح بالصلاحية",
                onAction = onRequestContactsPermission
            )

            PermissionStepCard(
                title = "3. استمرار العمل في الخلفية",
                description = "يساعد استثناء التطبيق من توفير البطارية على استمرار إرسال بيانات المكالمات المعلقة إلى الكمبيوتر.",
                granted = state.permissionHealth.isBatteryUnrestricted,
                actionLabel = "إعدادات البطارية",
                onAction = onOpenBatterySettings
            )

            Button(
                onClick = onNextToPairing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("متابعة إلى ربط الكمبيوتر")
            }

        } else {

            val session = state.activeSession

            if (session == null) {

                if (discovered.isNotEmpty()) {
                    Text(
                        "أجهزة RestPro المتاحة:",
                        fontWeight = FontWeight.SemiBold
                    )

                    discovered.forEach { server ->
                        OutlinedButton(
                            onClick = {
                                onSelectServer(server)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "${server.serviceName} (${server.host}:${server.port})"
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = state.deviceLabelInput,
                    onValueChange = onLabelChange,
                    label = {
                        Text("اسم هذا الهاتف داخل المطعم")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = state.manualHostInput,
                    onValueChange = onHostChange,
                    label = {
                        Text("عنوان IP ومنفذ كمبيوتر RestPro")
                    },
                    placeholder = {
                        Text("192.168.1.50:8443")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = state.pairingCodeInput,
                    onValueChange = onCodeChange,
                    label = {
                        Text("كود الاقتران (8 أرقام)")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = onInitiate,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("بدء طلب الاقتران")
                }

                TextButton(
                    onClick = onBackToPermissions,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("العودة إلى الخطوة السابقة")
                }

            } else {

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = Color.White
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "تحقق من تطابق الرمز مع الكمبيوتر",
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            session.serverName,
                            color = BrandConfig.OnSurfaceMuted
                        )

                        Text(
                            session.verificationCode,
                            style = MaterialTheme.typography.headlineLarge,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = BrandConfig.Primary
                        )

                        Text(
                            "بصمة شهادة TLS كاملة (SHA-256):\n${session.certFingerprintSha256}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = BrandConfig.OnSurfaceMuted
                        )

                        if (!session.phoneConfirmed) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        onConfirm(true)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("مطابق وموافق")
                                }

                                OutlinedButton(
                                    onClick = {
                                        onConfirm(false)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("رفض")
                                }
                            }
                        } else {
                            Text(
                                "تم التأكيد على الهاتف. بانتظار موافقة الكمبيوتر.",
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStepCard(
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    if (granted) "مفعّلة" else "مطلوبة",
                    color = if (granted)
                        BrandConfig.Success
                    else
                        BrandConfig.Warning,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = BrandConfig.OnSurfaceMuted
            )

            if (!granted) {
                OutlinedButton(
                    onClick = onAction,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
