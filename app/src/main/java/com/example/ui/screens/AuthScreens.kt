package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.data.local.entity.User
import com.example.domain.accounting.MoneyMath
import com.example.remoteconfig.RemoteConfigState
import com.example.security.PinHasher
import com.example.ui.components.StoreLogoAvatar
import java.io.File

@Composable
fun InitialAdminSetupScreen(
  authError: String?,
  onCompleteSetup: (
    adminName: String,
    pin: String,
    exchangeRateScaled100: Long,
    openingCashSypMinor: Long,
    remoteConfigUrl: String,
  ) -> Unit,
) {
  var adminName by remember { mutableStateOf("أحمد نوار المامو") }
  var pin by remember { mutableStateOf("") }
  var confirmPin by remember { mutableStateOf("") }
  var exchangeRateInput by remember { mutableStateOf("15000") }
  var openingCashInput by remember { mutableStateOf("0") }
  var remoteUrl by remember { mutableStateOf(BuildConfig.REMOTE_CONFIG_URL) }
  var localError by remember { mutableStateOf<String?>(null) }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .safeDrawingPadding(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 520.dp)
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(148.dp)
          .clip(MaterialTheme.shapes.large),
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_store_banner_1796931880358),
          contentDescription = "واجهة متجر خردوات المامو",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(
                  MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                  MaterialTheme.colorScheme.primary.copy(alpha = 0.90f),
                )
              )
            )
            .padding(16.dp),
          contentAlignment = Alignment.BottomStart,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StoreLogoAvatar(localLogoPath = null, modifier = Modifier.size(54.dp))
            Column {
              Text("متجر خردوات المامو", style = MaterialTheme.typography.titleLarge, color = androidx.compose.ui.graphics.Color.White)
              Text("تهيئة حساب المدير الأول — يعمل 100% دون إنترنت", style = MaterialTheme.typography.bodySmall, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f))
            }
          }
        }
      }

      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("إعداد المدير الأساسي والأمان", style = MaterialTheme.typography.titleMedium)

          OutlinedTextField(
            value = adminName,
            onValueChange = { adminName = it },
            label = { Text("اسم المدير الأساسي") },
            leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("setup_admin_name"),
          )

          OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
            label = { Text("رمز الدخول PIN (4 إلى 6 أرقام)") },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("setup_pin"),
          )

          OutlinedTextField(
            value = confirmPin,
            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
            label = { Text("تأكيد رمز PIN") },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("setup_confirm_pin"),
          )

          OutlinedTextField(
            value = exchangeRateInput,
            onValueChange = { exchangeRateInput = it },
            label = { Text("سعر صرف الدولار الابتدائي (ل.س لكل 1$)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("setup_exchange_rate"),
          )

          OutlinedTextField(
            value = openingCashInput,
            onValueChange = { openingCashInput = it },
            label = { Text("رصيد الصندوق الافتتاحي (ل.س)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("setup_opening_cash"),
          )

          OutlinedTextField(
            value = remoteUrl,
            onValueChange = { remoteUrl = it },
            label = { Text("رابط GitHub Pages للتحديثات عن بُعد (اختياري)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("setup_remote_url"),
          )

          val shownError = localError ?: authError
          if (shownError != null) {
            Text(shownError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
          }

          Button(
            onClick = {
              val rateScaled = MoneyMath.parseAmountToMinor(exchangeRateInput)
              val cashMinor = MoneyMath.parseAmountToMinor(openingCashInput) ?: 0L
              when {
                adminName.isBlank() -> localError = "يرجى إدخال اسم المدير"
                !PinHasher.isValidPinFormat(pin) -> localError = "رمز PIN يجب أن يكون 4 إلى 6 أرقام"
                pin != confirmPin -> localError = "رمزا PIN غير متطابقين"
                rateScaled == null || rateScaled <= 0L -> localError = "يرجى إدخال سعر صرف صحيح"
                else -> {
                  localError = null
                  onCompleteSetup(adminName, pin, rateScaled, cashMinor, remoteUrl)
                }
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(52.dp)
              .testTag("complete_initial_setup_button"),
          ) {
            Text("حفظ وبدء استخدام النظام", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
  }
}

@Composable
fun PinLoginScreen(
  users: List<User>,
  remoteConfigState: RemoteConfigState,
  authError: String?,
  onLogin: (userId: Long, pin: String) -> Unit,
) {
  var selectedUser by remember(users) { mutableStateOf(users.firstOrNull()) }
  LaunchedEffect(users) {
    if (selectedUser == null || users.none { it.id == selectedUser?.id }) {
      selectedUser = users.firstOrNull()
    }
  }
  var pin by remember { mutableStateOf("") }
  val splashFile = remember(remoteConfigState.localAssetPaths["splash"]) {
    remoteConfigState.localAssetPaths["splash"]?.let(::File)?.takeIf { it.exists() }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .safeDrawingPadding(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 460.dp)
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(132.dp)
          .clip(MaterialTheme.shapes.large),
      ) {
        if (splashFile != null) {
          AsyncImage(
            model = splashFile,
            contentDescription = "صورة البداية",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Image(
            painter = painterResource(id = R.drawable.img_store_banner_1796931880358),
            contentDescription = "صورة البداية",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
            .padding(16.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StoreLogoAvatar(localLogoPath = remoteConfigState.localAssetPaths["logo"], modifier = Modifier.size(48.dp))
            Text(
              text = remoteConfigState.activeConfig.branding.storeTitle.ifBlank { "متجر خردوات المامو" },
              style = MaterialTheme.typography.titleLarge,
              color = androidx.compose.ui.graphics.Color.White,
            )
            Text(
              text = remoteConfigState.activeConfig.branding.managerSubtitle.ifBlank { "إدارة أحمد نوار المامو" },
              style = MaterialTheme.typography.bodySmall,
              color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f),
            )
          }
        }
      }

      // User selector pills
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("اختر الحساب:", style = MaterialTheme.typography.labelLarge)
        users.forEach { user ->
          val isSelected = selectedUser?.id == user.id
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                selectedUser = user
                pin = ""
              }
              .testTag("login_user_${user.id}"),
            colors = CardDefaults.outlinedCardColors(
              containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
              else MaterialTheme.colorScheme.surface,
            ),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                  imageVector = if (user.role == "ADMIN") Icons.Default.AdminPanelSettings else Icons.Default.Person,
                  contentDescription = user.fullName,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                  Text(user.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                  Text(if (user.role == "ADMIN") "مدير النظام" else "موظف مبيعات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
              if (isSelected) {
                Text("محدد", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              }
            }
          }
        }
      }

      // PIN dots indicator
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp),
      ) {
        repeat(6) { idx ->
          val filled = idx < pin.length
          Box(
            modifier = Modifier
              .size(16.dp)
              .clip(CircleShape)
              .background(
                if (filled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
              ),
          )
        }
      }

      if (authError != null) {
        Text(
          text = authError,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
          textAlign = TextAlign.Center,
        )
      }

      // Numeric PIN Keypad (always LTR order 1-2-3 for familiar PIN entry)
      val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("CLR", "0", "DEL"),
      )
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { row ->
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { key ->
              Surface(
                modifier = Modifier
                  .size(width = 88.dp, height = 56.dp)
                  .clip(MaterialTheme.shapes.medium)
                  .clickable {
                    when (key) {
                      "CLR" -> pin = ""
                      "DEL" -> if (pin.isNotEmpty()) pin = pin.dropLast(1)
                      else -> if (pin.length < 6) pin += key
                    }
                  }
                  .testTag("pin_key_$key"),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shape = MaterialTheme.shapes.medium,
              ) {
                Box(contentAlignment = Alignment.Center) {
                  when (key) {
                    "DEL" -> Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "مسح رقم")
                    "CLR" -> Text("مسح", style = MaterialTheme.typography.labelLarge)
                    else -> Text(key, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }
      }

      Button(
        onClick = {
          selectedUser?.let { u -> onLogin(u.id, pin) }
        },
        enabled = selectedUser != null && pin.length in 4..6,
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .testTag("login_submit_button"),
      ) {
        Text("دخول للنظام", style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}
