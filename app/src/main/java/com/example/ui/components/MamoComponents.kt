package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.data.repository.DailyChartPoint
import com.example.domain.accounting.MoneyMath
import com.example.ui.theme.DebtCrimson
import com.example.ui.theme.ProfitEmerald
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.io.File
import java.util.concurrent.Executors

@Composable
fun StoreLogoAvatar(
  localLogoPath: String?,
  modifier: Modifier = Modifier,
) {
  val logoFile = remember(localLogoPath) { localLogoPath?.let(::File)?.takeIf { it.exists() } }
  if (logoFile != null) {
    AsyncImage(
      model = logoFile,
      contentDescription = "شعار متجر خردوات المامو",
      contentScale = ContentScale.Crop,
      modifier = modifier
        .clip(RoundedCornerShape(12.dp))
        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
    )
  } else {
    Image(
      painter = painterResource(id = R.drawable.img_mamo_emblem_1796931879845),
      contentDescription = "شعار متجر خردوات المامو",
      contentScale = ContentScale.Crop,
      modifier = modifier
        .clip(RoundedCornerShape(12.dp))
        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
    )
  }
}

@Composable
fun KpiMetricCard(
  title: String,
  primaryValue: String,
  secondaryValue: String? = null,
  icon: ImageVector,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Box(
          modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accentColor,
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Text(
        text = primaryValue,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (secondaryValue != null) {
        Text(
          text = secondaryValue,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun FinancialBarChart(
  points: List<DailyChartPoint>,
  modifier: Modifier = Modifier,
) {
  if (points.isEmpty()) {
    Box(modifier = modifier.height(170.dp), contentAlignment = Alignment.Center) {
      Text("لا توجد حركات مسجلة في هذه الفترة", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    return
  }

  val displayPoints = remember(points) {
    if (points.size > 12) {
      // Bucket down to max 10 bars for clean mobile visual spacing
      val chunkSize = (points.size + 9) / 10
      points.chunked(chunkSize).map { chunk ->
        DailyChartPoint(
          label = chunk.last().label,
          salesSypMinor = chunk.sumOf { it.salesSypMinor },
          purchasesSypMinor = chunk.sumOf { it.purchasesSypMinor },
          profitSypMinor = chunk.sumOf { it.profitSypMinor },
        )
      }
    } else points
  }

  val maxVal = remember(displayPoints) {
    displayPoints.maxOfOrNull { maxOf(it.salesSypMinor, it.purchasesSypMinor, kotlin.math.abs(it.profitSypMinor)) }
      ?.coerceAtLeast(100L) ?: 100L
  }

  val salesColor = MaterialTheme.colorScheme.primary
  val purchasesColor = MaterialTheme.colorScheme.tertiary
  val profitColor = ProfitEmerald
  val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

  Column(modifier = modifier) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ChartLegendDot("المبيعات", salesColor)
      ChartLegendDot("المشتريات", purchasesColor)
      ChartLegendDot("صافي الربح", profitColor)
    }
    Spacer(Modifier.height(10.dp))
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(150.dp),
    ) {
      val barGroupWidth = size.width / displayPoints.size.coerceAtLeast(1)
      val barWidth = (barGroupWidth * 0.22f).coerceIn(6f, 22f)
      val chartHeight = size.height - 12f

      // Subtle horizontal grid lines
      for (step in 1..3) {
        val y = chartHeight - (chartHeight * step / 4f)
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
      }

      displayPoints.forEachIndexed { idx, pt ->
        val groupCenterX = idx * barGroupWidth + barGroupWidth / 2f
        val salesH = (pt.salesSypMinor.toFloat() / maxVal.toFloat()) * chartHeight
        val purchH = (pt.purchasesSypMinor.toFloat() / maxVal.toFloat()) * chartHeight
        val profitH = (pt.profitSypMinor.coerceAtLeast(0L).toFloat() / maxVal.toFloat()) * chartHeight

        drawRoundRect(
          color = salesColor,
          topLeft = Offset(groupCenterX - barWidth * 1.6f, chartHeight - salesH),
          size = Size(barWidth, salesH.coerceAtLeast(2f)),
          cornerRadius = CornerRadius(4f, 4f),
        )
        drawRoundRect(
          color = purchasesColor,
          topLeft = Offset(groupCenterX - barWidth * 0.45f, chartHeight - purchH),
          size = Size(barWidth, purchH.coerceAtLeast(2f)),
          cornerRadius = CornerRadius(4f, 4f),
        )
        drawRoundRect(
          color = if (pt.profitSypMinor >= 0L) profitColor else DebtCrimson,
          topLeft = Offset(groupCenterX + barWidth * 0.7f, chartHeight - profitH),
          size = Size(barWidth, profitH.coerceAtLeast(2f)),
          cornerRadius = CornerRadius(4f, 4f),
        )
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      displayPoints.forEach { pt ->
        Text(
          text = pt.label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun ChartLegendDot(label: String, color: Color) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@Composable
fun CurrencyToggleRow(
  selectedCurrency: String,
  onSelectCurrency: (String) -> Unit,
  exchangeRateScaled100: Long,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("SYP" to "ليرة سورية", "USD" to "دولار أمريكي $").forEach { (code, label) ->
        val selected = selectedCurrency == code
        if (selected) {
          Button(
            onClick = { onSelectCurrency(code) },
            modifier = Modifier.testTag("currency_btn_$code"),
          ) { Text(label) }
        } else {
          OutlinedButton(
            onClick = { onSelectCurrency(code) },
            modifier = Modifier.testTag("currency_btn_$code"),
          ) { Text(label) }
        }
      }
    }
    Text(
      text = "1$ = ${MoneyMath.formatPlainAmount(exchangeRateScaled100)} ل.س",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@OptIn(ExperimentalGetImage::class)
@Composable
fun BarcodeScannerDialog(
  onBarcodeDetected: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var hasPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    )
  }
  var manualCode by remember { mutableStateOf("") }

  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted ->
    hasPermission = granted
  }

  LaunchedEffect(Unit) {
    if (!hasPermission) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = MaterialTheme.shapes.large,
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 4.dp,
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.QrCodeScanner, contentDescription = "ماسح الباركود", tint = MaterialTheme.colorScheme.primary)
            Text("مسح الباركود", style = MaterialTheme.typography.titleMedium)
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "إغلاق")
          }
        }

        if (hasPermission) {
          val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
          val barcodeScanner = remember { BarcodeScanning.getClient() }
          var detected by remember { mutableStateOf(false) }

          DisposableEffect(Unit) {
            onDispose {
              barcodeScanner.close()
              cameraExecutor.shutdown()
            }
          }

          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(230.dp)
              .clip(MaterialTheme.shapes.medium)
              .background(Color.Black),
          ) {
            AndroidView(
              modifier = Modifier.fillMaxSize(),
              factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                  layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                  )
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                  val provider = cameraProviderFuture.get()
                  val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                  }
                  val analyzer = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                      analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        val mediaImage = imageProxy.image
                        if (mediaImage != null && !detected) {
                          val input = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                          barcodeScanner.process(input)
                            .addOnSuccessListener { barcodes ->
                              val code = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                              if (code != null && !detected) {
                                detected = true
                                onBarcodeDetected(code)
                              }
                            }
                            .addOnCompleteListener { imageProxy.close() }
                        } else {
                          imageProxy.close()
                        }
                      }
                    }
                  runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analyzer)
                  }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
              },
            )
          }
        } else {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("لم يتم منح إذن الكاميرا. يمكنك منح الإذن أو إدخال الباركود يدوياً / عبر قارئ USB.", style = MaterialTheme.typography.bodyMedium)
              Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                Text("طلب إذن الكاميرا")
              }
            }
          }
        }

        OutlinedTextField(
          value = manualCode,
          onValueChange = { manualCode = it },
          label = { Text("أو أدخل الباركود / SKU يدوياً") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("إلغاء") }
          Spacer(Modifier.width(8.dp))
          Button(
            onClick = { if (manualCode.isNotBlank()) onBarcodeDetected(manualCode.trim()) },
            enabled = manualCode.isNotBlank(),
          ) { Text("اعتماد") }
        }
      }
    }
  }
}

@Composable
fun ConfirmActionDialog(
  title: String,
  message: String,
  confirmLabel: String = "تأكيد",
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, style = MaterialTheme.typography.titleMedium) },
    text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
    confirmButton = {
      Button(onClick = onConfirm) { Text(confirmLabel) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}
