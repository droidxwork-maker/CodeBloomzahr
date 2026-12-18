package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ai.providers.VisionServiceType
import com.example.data.db.VisionServiceEntity
import com.example.security.SecurityGuards
import com.example.ui.theme.LocalAgentColors

@Composable
fun VisionServicesSettingsSection(
    visionServices: List<VisionServiceEntity>,
    testStatus: Map<String, String>,
    onAddClick: () -> Unit,
    onEditClick: (VisionServiceEntity) -> Unit,
    onSetDefault: (String) -> Unit,
    onTest: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val agentColors = LocalAgentColors.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Visibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (isRtl) "سرویس‌های تحلیل تصویر (Vision)" else "Vision Analysis Services",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (isRtl) {
                    "اختیاری ولی حرفه‌ای: کلید یک مدل بینایی (مثل Gemini Vision یا OpenAI GPT-4o) را وارد کنید تا ایجنت ویدیو فریم‌های کلیدی را با شبکه مختصاتی دقیق ببیند، دست‌ها/کادر گیم‌پلی را تشخیص دهد و پیش‌نمایش را بازبینی کند."
                } else {
                    "Optional pro boost: Add a Vision API key (Gemini Vision, OpenAI GPT-4o, OpenRouter, or compatible) so Video Agent can inspect coordinate-gridded frames, locate gameplay/gestures accurately, and visually verify previews."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(12.dp)
            )
        }

        visionServices.forEach { svc ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (svc.isDefault) MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                    else agentColors.cardBorder.copy(alpha = 0.55f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = svc.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (svc.isDefault) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Default",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${svc.defaultModelId} • ${svc.maskedApiKey.ifBlank { "No key" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onSetDefault(svc.id) },
                                modifier = Modifier.testTag("vision_default_btn_${svc.id}")
                            ) {
                                Icon(
                                    imageVector = if (svc.isDefault) Icons.Default.Star else Icons.Outlined.StarOutline,
                                    contentDescription = if (isRtl) "پیش‌فرض" else "Set default",
                                    tint = if (svc.isDefault) agentColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onEditClick(svc) },
                                modifier = Modifier.testTag("vision_edit_btn_${svc.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = if (isRtl) "ویرایش" else "Edit",
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDelete(svc.id) },
                                modifier = Modifier.testTag("vision_delete_btn_${svc.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = if (isRtl) "حذف" else "Delete",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onTest(svc.id) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("vision_test_btn_${svc.id}")
                        ) {
                            Text(if (isRtl) "تست اتصال" else "Test")
                        }
                        testStatus[svc.id]?.let { st ->
                            Text(
                                text = st,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (st.startsWith("CONNECTION_OK") || st.startsWith("CONNECTED")) agentColors.verified else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onAddClick,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("add_vision_service_button")
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (isRtl) "افزودن سرویس تحلیل تصویر" else "Add Vision Analysis Service")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditVisionServiceDialog(
    initialService: VisionServiceEntity? = null,
    onSave: (
        id: String?,
        type: VisionServiceType,
        displayName: String,
        rawKey: String?,
        baseUrl: String,
        endpointPath: String,
        defaultModelId: String,
        setAsDefault: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val initialType = remember(initialService?.id) {
        initialService?.serviceType?.let { runCatching { VisionServiceType.valueOf(it) }.getOrNull() }
    }
    var selectedType by remember(initialService?.id) {
        mutableStateOf(initialType ?: VisionServiceType.GEMINI_VISION)
    }
    var displayName by remember(initialService?.id) {
        mutableStateOf(initialService?.displayName ?: selectedType.displayName)
    }
    var hasCustomDisplayName by remember(initialService?.id) {
        mutableStateOf(
            initialService != null &&
                initialType != null &&
                initialService.displayName != initialType.displayName
        )
    }
    var rawApiKey by remember(initialService?.id) { mutableStateOf("") }
    var baseUrl by remember(initialService?.id) {
        mutableStateOf(initialService?.baseUrl ?: selectedType.defaultBaseUrl)
    }
    var endpointPath by remember(initialService?.id) {
        mutableStateOf(
            initialService?.customEndpointPath?.ifBlank { selectedType.defaultEndpointPath }
                ?: selectedType.defaultEndpointPath
        )
    }
    var defaultModel by remember(initialService?.id) {
        mutableStateOf(
            initialService?.defaultModelId?.ifBlank { selectedType.defaultModels.firstOrNull().orEmpty() }
                ?: selectedType.defaultModels.first()
        )
    }
    var setAsDefault by remember(initialService?.id) {
        mutableStateOf(initialService?.isDefault ?: true)
    }
    var validationError by remember(initialService?.id) { mutableStateOf<String?>(null) }

    val ltrTextStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialService != null) {
                    if (isRtl) "ویرایش سرویس تحلیل تصویر" else "Edit Vision Service"
                } else {
                    if (isRtl) "افزودن سرویس تحلیل تصویر" else "Add Vision Service"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VisionServiceType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = {
                                selectedType = t
                                if (!hasCustomDisplayName) displayName = t.displayName
                                baseUrl = t.defaultBaseUrl
                                endpointPath = t.defaultEndpointPath
                                defaultModel = t.defaultModels.firstOrNull().orEmpty()
                                validationError = null
                            },
                            label = {
                                Text(
                                    text = when (t) {
                                        VisionServiceType.GEMINI_VISION -> "Gemini Vision"
                                        VisionServiceType.OPENAI_VISION -> "OpenAI GPT-4o"
                                        VisionServiceType.OPENROUTER_VISION -> "OpenRouter"
                                        VisionServiceType.CUSTOM_VISION_API -> "Custom API"
                                    },
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = {
                        displayName = it
                        hasCustomDisplayName = true
                    },
                    label = { Text(if (isRtl) "نام نمایشی" else "Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = rawApiKey,
                    onValueChange = {
                        rawApiKey = it
                        validationError = null
                    },
                    label = {
                        Text(
                            if (initialService != null && initialService.maskedApiKey.isNotBlank()) {
                                if (isRtl) "کلید API جدید (خالی = حفظ فعلی)" else "New API Key (blank keeps current)"
                            } else {
                                if (isRtl) "کلید API تحلیل تصویر" else "Vision API Key"
                            }
                        )
                    },
                    textStyle = ltrTextStyle,
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vision_api_key_input")
                )

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        validationError = null
                    },
                    label = { Text("Base URL") },
                    textStyle = ltrTextStyle,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = endpointPath,
                    onValueChange = { endpointPath = it },
                    label = { Text("Endpoint Path") },
                    textStyle = ltrTextStyle,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = defaultModel,
                    onValueChange = { defaultModel = it },
                    label = { Text("Model ID") },
                    textStyle = ltrTextStyle,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vision_model_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = setAsDefault,
                        onCheckedChange = { setAsDefault = it }
                    )
                    Text(
                        text = if (isRtl) "استفاده به عنوان سرویس پیش‌فرض" else "Set as default Vision service",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                validationError?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanBase = baseUrl.trim().ifBlank { selectedType.defaultBaseUrl }
                    val urlCheck = SecurityGuards.validateWebUrl(
                        cleanBase,
                        allowHttpForCustomApi = (selectedType == VisionServiceType.CUSTOM_VISION_API)
                    )
                    if (urlCheck is SecurityGuards.UrlValidationResult.Invalid) {
                        validationError = urlCheck.reason
                        return@Button
                    }
                    val hasExistingKey = initialService?.encryptedApiKey?.isNotBlank() == true
                    if (selectedType.requiresApiKey && rawApiKey.isBlank() && !hasExistingKey) {
                        validationError = if (isRtl) "وارد کردن کلید API الزامی است." else "API key is required."
                        return@Button
                    }
                    if (defaultModel.isBlank()) {
                        validationError = if (isRtl) "شناسه مدل الزامی است." else "Model ID is required."
                        return@Button
                    }
                    onSave(
                        initialService?.id,
                        selectedType,
                        displayName.trim().ifBlank { selectedType.displayName },
                        rawApiKey.trim().takeIf { it.isNotEmpty() },
                        cleanBase,
                        endpointPath.trim().ifBlank { selectedType.defaultEndpointPath },
                        defaultModel.trim(),
                        setAsDefault
                    )
                },
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("vision_save_button")
            ) {
                Text(if (isRtl) "ذخیره" else "Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(if (isRtl) "انصراف" else "Cancel")
            }
        }
    )
}
