package com.example.printing

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.local.entity.SalesInvoice
import com.example.data.local.entity.SalesInvoiceItem
import com.example.domain.accounting.MoneyMath
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfInvoiceGenerator {
  fun generateSalesInvoicePdf(
    context: Context,
    invoice: SalesInvoice,
    items: List<SalesInvoiceItem>,
    customerName: String?,
  ): File {
    val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
    val outFile = File(dir, "${invoice.invoiceNumber}.pdf")

    val pdf = PdfDocument()
    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
    val page = pdf.startPage(pageInfo)
    drawInvoicePage(page.canvas, invoice, items, customerName)
    pdf.finishPage(page)

    FileOutputStream(outFile).use { pdf.writeTo(it) }
    pdf.close()
    return outFile
  }

  fun sharePdf(context: Context, pdfFile: File, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = "application/pdf"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, title)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, title))
  }

  fun printPdf(context: Context, pdfFile: File, jobName: String) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    val adapter = object : PrintDocumentAdapter() {
      override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback?,
        extras: android.os.Bundle?,
      ) {
        if (cancellationSignal?.isCanceled == true) {
          callback?.onLayoutCancelled()
          return
        }
        val info = PrintDocumentInfo.Builder(pdfFile.name)
          .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
          .build()
        callback?.onLayoutFinished(info, true)
      }

      override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback?,
      ) {
        runCatching {
          FileInputStream(pdfFile).use { input ->
            FileOutputStream(destination?.fileDescriptor).use { output ->
              input.copyTo(output)
            }
          }
        }.onSuccess {
          callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        }.onFailure {
          callback?.onWriteFailed(it.message)
        }
      }
    }
    printManager.print(jobName, adapter, PrintAttributes.Builder().build())
  }

  private fun drawInvoicePage(
    canvas: Canvas,
    invoice: SalesInvoice,
    items: List<SalesInvoiceItem>,
    customerName: String?,
  ) {
    val headerBgPaint = Paint().apply { color = Color.rgb(15, 41, 74) }
    val titlePaint = Paint().apply {
      color = Color.WHITE
      textSize = 20f
      isFakeBoldText = true
      textAlign = Paint.Align.RIGHT
      isAntiAlias = true
    }
    val subTitlePaint = Paint().apply {
      color = Color.rgb(220, 231, 245)
      textSize = 12f
      textAlign = Paint.Align.RIGHT
      isAntiAlias = true
    }
    val bodyPaint = Paint().apply {
      color = Color.rgb(15, 23, 42)
      textSize = 12f
      textAlign = Paint.Align.RIGHT
      isAntiAlias = true
    }
    val boldPaint = Paint().apply {
      color = Color.rgb(15, 23, 42)
      textSize = 13f
      isFakeBoldText = true
      textAlign = Paint.Align.RIGHT
      isAntiAlias = true
    }
    val linePaint = Paint().apply {
      color = Color.rgb(203, 213, 225)
      strokeWidth = 1f
    }

    canvas.drawRect(0f, 0f, 595f, 96f, headerBgPaint)
    canvas.drawText("متجر خردوات المامو", 560f, 38f, titlePaint)
    canvas.drawText("إدارة أحمد نوار المامو — فاتورة مبيعات", 560f, 62f, subTitlePaint)
    canvas.drawText("رقم الفاتورة: ${invoice.invoiceNumber}", 560f, 82f, subTitlePaint)

    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(invoice.createdAt))
    var y = 126f
    canvas.drawText("التاريخ: $dateStr", 560f, y, bodyPaint)
    canvas.drawText("العميل: ${customerName ?: "زبون نقدي"}", 250f, y, bodyPaint)
    y += 22f
    canvas.drawText("العملة: ${invoice.currency}", 560f, y, bodyPaint)
    canvas.drawText("حالة الفاتورة: ${if (invoice.isReturn) "مرتجع" else invoice.paymentType}", 250f, y, bodyPaint)
    y += 16f
    canvas.drawLine(35f, y, 560f, y, linePaint)
    y += 22f

    // Table Header
    canvas.drawText("المنتج", 560f, y, boldPaint)
    canvas.drawText("الكمية", 330f, y, boldPaint)
    canvas.drawText("السعر", 225f, y, boldPaint)
    canvas.drawText("الإجمالي", 110f, y, boldPaint)
    y += 10f
    canvas.drawLine(35f, y, 560f, y, linePaint)
    y += 20f

    for (item in items) {
      if (y > 720f) break
      canvas.drawText(item.productNameSnapshot.take(32), 560f, y, bodyPaint)
      canvas.drawText("${MoneyMath.formatQuantity(item.quantityMilli)} ${item.unitSnapshot}", 330f, y, bodyPaint)
      canvas.drawText(MoneyMath.formatMoney(item.unitPriceMinor, invoice.currency), 225f, y, bodyPaint)
      canvas.drawText(MoneyMath.formatMoney(item.lineTotalMinor, invoice.currency), 110f, y, bodyPaint)
      y += 22f
    }

    y += 10f
    canvas.drawLine(35f, y, 560f, y, linePaint)
    y += 26f
    canvas.drawText("المجموع الفرعي: ${MoneyMath.formatMoney(invoice.subtotalMinor, invoice.currency)}", 560f, y, bodyPaint)
    y += 20f
    if (invoice.discountMinor > 0L) {
      canvas.drawText("الخصم: ${MoneyMath.formatMoney(invoice.discountMinor, invoice.currency)}", 560f, y, bodyPaint)
      y += 20f
    }
    canvas.drawText("الإجمالي النهائي: ${MoneyMath.formatMoney(invoice.totalMinor, invoice.currency)}", 560f, y, boldPaint)
    y += 20f
    canvas.drawText("المدفوع: ${MoneyMath.formatMoney(invoice.paidMinor, invoice.currency)}", 560f, y, bodyPaint)
    y += 20f
    canvas.drawText("المتبقي: ${MoneyMath.formatMoney(invoice.remainingMinor, invoice.currency)}", 560f, y, boldPaint)
    if (invoice.currency == "USD") {
      y += 20f
      canvas.drawText("المعادل بالليرة السورية: ${MoneyMath.formatMoney(invoice.baseTotalSypMinor, "SYP")}", 560f, y, bodyPaint)
    }
  }
}
