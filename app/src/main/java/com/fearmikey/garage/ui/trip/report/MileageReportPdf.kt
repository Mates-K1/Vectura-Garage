package com.fearmikey.garage.ui.trip.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import com.fearmikey.garage.R
import com.fearmikey.garage.data.trip.CategoryTotal
import com.fearmikey.garage.data.trip.TripDates
import com.fearmikey.garage.data.trip.TripDeduction
import com.fearmikey.garage.data.trip.TripUnits
import com.fearmikey.garage.ui.util.formatMoney
import com.fearmikey.garage.ui.util.labelRes
import com.fearmikey.garage.ui.util.toDisplayDate
import java.io.OutputStream

/**
 * The mileage report as a PDF (DECISIONS D13), drawn with [PdfDocument] on US Letter pages like the
 * service book (MaintenanceExportScreen.generatePdf): same slate/blue palette, banner, footer with
 * "Page x of y". Fixed row heights, so the page count is known before drawing.
 */
object MileageReportPdf {

    private const val PAGE_WIDTH = 612
    private const val PAGE_HEIGHT = 792
    private const val MARGIN_LEFT = 36f
    private const val MARGIN_RIGHT = 576f
    private const val MARGIN_TOP = 36f
    private const val CONTENT_BOTTOM = 748f
    private const val ROW_HEIGHT = 16f
    private const val TABLE_HEADER_HEIGHT = 20f

    private val SLATE_800 = Color.rgb(30, 41, 59)
    private val BLUE_600 = Color.rgb(37, 99, 235)
    private val SLATE_900 = Color.rgb(15, 23, 42)
    private val SLATE_700 = Color.rgb(51, 65, 85)
    private val SLATE_500 = Color.rgb(100, 116, 139)
    private val SLATE_200 = Color.rgb(226, 232, 240)
    private val SLATE_100 = Color.rgb(241, 245, 249)
    private val SLATE_50 = Color.rgb(248, 250, 252)

    fun write(context: Context, state: MileageReportUiState, out: OutputStream) {
        val unit = state.unitSystem
        val symbol = state.currency.symbol
        fun str(id: Int, vararg args: Any): String = context.getString(id, *args)
        fun money(value: Double) = formatMoney(value, symbol)
        fun distance(miles: Double) = TripUnits.formatDistance(miles, unit)

        val paint = { size: Float, bold: Boolean, color: Int ->
            TextPaint().apply {
                typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
                textSize = size
                this.color = color
                isAntiAlias = true
            }
        }
        val titlePaint = paint(15f, true, Color.WHITE)
        val subtitlePaint = paint(9f, false, Color.rgb(203, 213, 225))
        val sectionPaint = paint(11f, true, SLATE_900)
        val labelPaint = paint(8.5f, true, SLATE_500)
        val bodyPaint = paint(8.5f, false, SLATE_700)
        val boldPaint = paint(9f, true, SLATE_900)
        val footerPaint = paint(8f, false, SLATE_500)
        val fill = Paint().apply { style = Paint.Style.FILL }
        val stroke = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = SLATE_200 }
        fun fit(text: String, p: TextPaint, width: Float) = TextUtils.ellipsize(text, p, width, TextUtils.TruncateAt.END).toString()
        fun right(c: Canvas, text: String, xRight: Float, y: Float, p: TextPaint, width: Float) {
            val t = fit(text, p, width)
            c.drawText(t, xRight - p.measureText(t), y, p)
        }

        val vehicleText = state.vehicleId?.let { state.vehicleName(it) } ?: str(R.string.mileage_report_all_vehicles)
        val rangeText = str(R.string.mileage_report_range, state.range.start.toDisplayDate(), state.range.endInclusive.toDisplayDate())
        val showVehicleColumn = state.vehicleId == null

        // Summary block height: header + 3 deductible rows + total + gap + 3 non-deductible rows + total.
        val summaryHeight = 18f + (3 + 1) * ROW_HEIGHT + 10f + 18f + (3 + 1) * ROW_HEIGHT + 8f
        val firstPageTableTop = MARGIN_TOP + 56f + 12f + summaryHeight + 16f + 18f
        val laterPageTableTop = MARGIN_TOP + 34f
        val firstPageRows = ((CONTENT_BOTTOM - firstPageTableTop - TABLE_HEADER_HEIGHT) / ROW_HEIGHT).toInt().coerceAtLeast(0)
        val laterPageRows = ((CONTENT_BOTTOM - laterPageTableTop - TABLE_HEADER_HEIGHT) / ROW_HEIGHT).toInt()
        val remaining = (state.trips.size - firstPageRows).coerceAtLeast(0)
        val totalPages = 1 + (remaining + laterPageRows - 1) / laterPageRows

        val document = PdfDocument()
        try {
            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas

            fun footer() {
                canvas.drawLine(MARGIN_LEFT, 760f, MARGIN_RIGHT, 760f, Paint().apply { color = SLATE_200; strokeWidth = 0.8f })
                canvas.drawText(fit(str(R.string.mileage_pdf_footer), footerPaint, 380f), MARGIN_LEFT, 772f, footerPaint)
                right(canvas, str(R.string.pdf_page_of, pageNumber, totalPages), MARGIN_RIGHT, 772f, footerPaint, 150f)
            }

            // --- Banner ---
            var y = MARGIN_TOP
            fill.color = SLATE_800
            canvas.drawRoundRect(RectF(MARGIN_LEFT, y, MARGIN_RIGHT, y + 54f), 6f, 6f, fill)
            canvas.drawText(fit(str(R.string.mileage_report_title), titlePaint, 360f), MARGIN_LEFT + 12f, y + 24f, titlePaint)
            canvas.drawText(fit("$vehicleText · $rangeText", subtitlePaint, 510f), MARGIN_LEFT + 12f, y + 42f, subtitlePaint)
            right(canvas, str(R.string.pdf_generated, System.currentTimeMillis().toDisplayDate()), MARGIN_RIGHT - 12f, y + 24f, subtitlePaint, 160f)
            y += 56f
            canvas.drawLine(MARGIN_LEFT, y, MARGIN_RIGHT, y, Paint().apply { color = BLUE_600; strokeWidth = 2.5f })
            y += 12f

            // --- Summary ---
            val summaryRect = RectF(MARGIN_LEFT, y, MARGIN_RIGHT, y + summaryHeight)
            fill.color = SLATE_50
            canvas.drawRoundRect(summaryRect, 6f, 6f, fill)
            canvas.drawRoundRect(summaryRect, 6f, 6f, stroke)
            val colCategory = MARGIN_LEFT + 12f
            val colTripsRight = MARGIN_LEFT + 230f
            val colDistanceRight = MARGIN_LEFT + 330f
            val colExtrasRight = MARGIN_LEFT + 430f
            val colAmountRight = MARGIN_RIGHT - 12f

            fun summaryHeader(title: String, withMoney: Boolean) {
                y += 14f
                canvas.drawText(fit(title, sectionPaint, 200f), colCategory, y, sectionPaint)
                right(canvas, str(R.string.mileage_report_col_trips), colTripsRight, y, labelPaint, 80f)
                right(canvas, str(R.string.mileage_csv_distance, unit.distanceUnit), colDistanceRight, y, labelPaint, 95f)
                if (withMoney) {
                    right(canvas, str(R.string.mileage_report_col_tolls_parking), colExtrasRight, y, labelPaint, 95f)
                    right(canvas, str(R.string.mileage_report_col_amount), colAmountRight, y, labelPaint, 95f)
                }
                y += 4f
            }
            fun summaryRow(name: String, trips: Int, miles: Double, extras: Double?, amount: Double?, bold: Boolean) {
                y += ROW_HEIGHT
                val p = if (bold) boldPaint else bodyPaint
                canvas.drawText(fit(name, p, 200f), colCategory, y, p)
                right(canvas, trips.toString(), colTripsRight, y, p, 80f)
                right(canvas, distance(miles), colDistanceRight, y, p, 95f)
                extras?.let { right(canvas, money(it), colExtrasRight, y, p, 95f) }
                amount?.let { right(canvas, money(it), colAmountRight, y, p, 95f) }
            }
            fun CategoryTotal.name() = context.getString(category.labelRes)

            val summary = state.summary
            summaryHeader(str(R.string.mileage_report_deductible), withMoney = true)
            summary.deductible.forEach { summaryRow(it.name(), it.trips, it.miles, it.tolls + it.parking, it.amount, bold = false) }
            summaryRow(
                str(R.string.mileage_report_total_deductible),
                summary.deductible.sumOf { it.trips }, summary.deductibleMiles,
                summary.deductible.sumOf { it.tolls + it.parking }, summary.deductibleAmount, bold = true,
            )
            y += 10f
            summaryHeader(str(R.string.mileage_report_non_deductible), withMoney = false)
            summary.nonDeductible.forEach { summaryRow(it.name(), it.trips, it.miles, null, null, bold = false) }
            summaryRow(
                str(R.string.mileage_report_total_non_deductible),
                summary.nonDeductible.sumOf { it.trips }, summary.nonDeductibleMiles, null, null, bold = true,
            )
            y = summaryRect.bottom + 16f

            // --- Trip table ---
            canvas.drawText(fit(str(R.string.mileage_report_trip_list), sectionPaint, 300f), MARGIN_LEFT, y + 12f, sectionPaint)
            y += 18f

            val colDate = MARGIN_LEFT + 6f
            val colVehicle = MARGIN_LEFT + 110f
            val colCat = if (showVehicleColumn) MARGIN_LEFT + 198f else MARGIN_LEFT + 110f
            val colNotes = colCat + 70f
            val colTripDistanceRight = MARGIN_LEFT + 440f
            val colTripAmountRight = MARGIN_RIGHT - 6f
            val notesWidth = colTripDistanceRight - 70f - colNotes

            fun tableHeader() {
                fill.color = SLATE_100
                canvas.drawRect(MARGIN_LEFT, y, MARGIN_RIGHT, y + TABLE_HEADER_HEIGHT, fill)
                val ty = y + 13f
                canvas.drawText(fit(str(R.string.mileage_csv_date), labelPaint, 100f), colDate, ty, labelPaint)
                if (showVehicleColumn) canvas.drawText(fit(str(R.string.mileage_csv_vehicle), labelPaint, 84f), colVehicle, ty, labelPaint)
                canvas.drawText(fit(str(R.string.mileage_csv_category), labelPaint, 66f), colCat, ty, labelPaint)
                canvas.drawText(fit(str(R.string.mileage_csv_notes), labelPaint, notesWidth), colNotes, ty, labelPaint)
                right(canvas, str(R.string.mileage_csv_distance, unit.distanceUnit), colTripDistanceRight, ty, labelPaint, 66f)
                right(canvas, str(R.string.mileage_report_col_amount), colTripAmountRight, ty, labelPaint, 80f)
                y += TABLE_HEADER_HEIGHT
            }

            tableHeader()
            if (state.trips.isEmpty()) {
                y += ROW_HEIGHT
                canvas.drawText(str(R.string.mileage_report_empty), colDate, y - 4f, bodyPaint)
            }
            var rowsLeft = firstPageRows
            state.trips.forEachIndexed { index, trip ->
                if (rowsLeft == 0) {
                    footer()
                    document.finishPage(page)
                    pageNumber++
                    page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = MARGIN_TOP
                    fill.color = SLATE_800
                    canvas.drawRect(MARGIN_LEFT, y, MARGIN_RIGHT, y + 24f, fill)
                    canvas.drawText(fit("${str(R.string.mileage_report_title)} · $vehicleText · $rangeText", paint(9f, true, Color.WHITE), 520f), MARGIN_LEFT + 8f, y + 16f, paint(9f, true, Color.WHITE))
                    y = laterPageTableTop
                    tableHeader()
                    rowsLeft = laterPageRows
                }
                if (index % 2 == 1) {
                    fill.color = SLATE_50
                    canvas.drawRect(MARGIN_LEFT, y, MARGIN_RIGHT, y + ROW_HEIGHT, fill)
                }
                val ty = y + 11f
                val time = TripDates.localTime(trip.startDate)
                val dateText = trip.startDate.toDisplayDate() +
                    (time?.let { " " + android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(trip.startDate)) } ?: "")
                canvas.drawText(fit(dateText, bodyPaint, 102f), colDate, ty, bodyPaint)
                if (showVehicleColumn) canvas.drawText(fit(state.vehicleName(trip.vehicleId), bodyPaint, 84f), colVehicle, ty, bodyPaint)
                canvas.drawText(fit(context.getString(trip.category.labelRes), bodyPaint, 66f), colCat, ty, bodyPaint)
                canvas.drawText(fit(trip.notes.replace('\n', ' '), bodyPaint, notesWidth), colNotes, ty, bodyPaint)
                right(canvas, distance(TripUnits.miles(trip, unit)), colTripDistanceRight, ty, bodyPaint, 66f)
                TripDeduction.amount(trip, unit)?.let { right(canvas, money(it), colTripAmountRight, ty, bodyPaint, 80f) }
                y += ROW_HEIGHT
                rowsLeft--
            }
            footer()
            document.finishPage(page)
            document.writeTo(out)
        } finally {
            // PdfDocument.writeTo above writes the finished pages to the stream (not HTML).
            document.close()
        }
    }
}
